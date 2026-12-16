package com.mockrun.app.core.designsystem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.mockrun.app.util.Diag
import com.mockrun.app.util.logFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Manages custom wallpaper persistence and the default solid-color background.
 * Eliminates unnecessary preset themes, keeping only custom album wallpaper.
 */
object BackgroundThemeManager {
    private const val TAG = "BackgroundTheme"
    private const val PREFS_NAME = "fake_gps_ui_prefs"
    private const val KEY_HAS_CUSTOM_WALLPAPER = "bg_has_custom_wallpaper"
    private const val WALLPAPER_FILE_NAME = "custom_wallpaper.jpg"

    /**
     * 计算 2 的幂次下采样率，使解码后的位图不超过目标尺寸。
     *
     * 壁纸只作为背景显示，无需原始分辨率；不做下采样时一张 4000×3000 的
     * 照片解码后约占 48 MB 堆内存，在中低端机上会触发 OOM。
     *
     * 可见性为 internal 而非 private：调用方 AppBackground 是同文件内的
     * 顶层 composable，不在本 object 内。
     */
    internal fun calculateInSampleSize(
        width: Int, height: Int,
        reqWidth: Int, reqHeight: Int
    ): Int {
        if (width <= 0 || height <= 0 || reqWidth <= 0 || reqHeight <= 0) return 1
        var sampleSize = 1
        while (sampleSize < (1 shl 30) &&
            (height > reqHeight.toLong() * sampleSize || width > reqWidth.toLong() * sampleSize)
        ) {
            sampleSize *= 2
        }
        return sampleSize
    }

    val hasCustomWallpaper = mutableStateOf(false)
    val customWallpaperTimestamp = mutableLongStateOf(0L)

    fun initialize(context: Context) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wallpaperFile = File(context.filesDir, WALLPAPER_FILE_NAME)
        val isCustom = sp.getBoolean(KEY_HAS_CUSTOM_WALLPAPER, false) && wallpaperFile.exists() && wallpaperFile.length() > 0L
        hasCustomWallpaper.value = isCustom
        if (wallpaperFile.exists()) {
            customWallpaperTimestamp.longValue = wallpaperFile.lastModified()
        }
    }

    /**
     * 先在私有目录内完成复制、刷盘与解码，最后才替换当前壁纸。
     * 读图不占用提交锁；新选择和“恢复默认”都能使较早的导入失效。
     */
    private val wallpaperLock = Any()
    private var requestId = 0L

    /** Serialize a backup snapshot or a replacement with wallpaper imports. */
    internal fun <T> withBackupLock(replacing: Boolean, action: () -> T): T =
        synchronized(wallpaperLock) {
            if (replacing) ++requestId
            action()
        }

    suspend fun setCustomWallpaper(context: Context, uri: Uri): Boolean =
        importWallpaper(context) { context.contentResolver.openInputStream(uri) }

    internal suspend fun importWallpaper(context: Context, openSource: () -> InputStream?): Boolean {
        val request = synchronized(wallpaperLock) { ++requestId }
        return withContext(Dispatchers.IO) {
            var pending: File? = null
            try {
                val file = getWallpaperFile(context)
                openSource()?.use { input ->
                    val staged = File.createTempFile("wallpaper-", ".pending", context.filesDir)
                    pending = staged
                    FileOutputStream(staged).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (count == 0) return@withContext false
                            output.write(buffer, 0, count)
                        }
                        output.fd.sync()
                    }
                } ?: return@withContext false
                val staged = pending ?: return@withContext false
                if (staged.length() == 0L) return@withContext false

                // 与渲染共用解码器；先验证缩略图，避免载入整张原图。
                ensureActive()
                val preview = decodeWallpaper(staged, 256, 256) ?: return@withContext false
                preview.recycle()

                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                synchronized(wallpaperLock) {
                    ensureActive()
                    if (request != requestId) return@synchronized false
                    Files.move(
                        staged.toPath(), file.toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
                    )
                    prefs.edit().putBoolean(KEY_HAS_CUSTOM_WALLPAPER, true).apply()
                    bumpTimestamp()
                    hasCustomWallpaper.value = true
                    true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Diag.w(TAG, "保存自定义壁纸失败", e)
                false
            } finally {
                pending?.delete()
            }
        }
    }

    private fun bumpTimestamp() {
        customWallpaperTimestamp.longValue =
            maxOf(System.currentTimeMillis(), customWallpaperTimestamp.longValue + 1)
    }

    fun clearCustomWallpaper(context: Context) {
        synchronized(wallpaperLock) {
            ++requestId
            try {
                val wallpaperFile = getWallpaperFile(context)
                if (wallpaperFile.exists() && !wallpaperFile.delete()) {
                    Diag.w(TAG, "删除自定义壁纸文件失败")
                }
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_HAS_CUSTOM_WALLPAPER, false)
                    .apply()
                bumpTimestamp()
                hasCustomWallpaper.value = false
            } catch (e: Exception) {
                Diag.w(TAG, "恢复默认背景失败", e)
            }
        }
    }

    fun getWallpaperFile(context: Context): File {
        return File(context.filesDir, WALLPAPER_FILE_NAME)
    }
}

private fun decodeWallpaper(file: File, maxWidth: Int, maxHeight: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val opts = BitmapFactory.Options().apply {
        inSampleSize = BackgroundThemeManager.calculateInSampleSize(
            bounds.outWidth, bounds.outHeight, maxWidth, maxHeight
        )
    }
    return BitmapFactory.decodeFile(file.absolutePath, opts)
}

/**
 * Renders the global Material 3 background.
 * A custom photo receives a strong surface scrim so foreground text keeps AA contrast.
 */
@Composable
fun AppBackground(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val isCustom by BackgroundThemeManager.hasCustomWallpaper
    val timestamp by BackgroundThemeManager.customWallpaperTimestamp

    val customBitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null,
        key1 = isCustom,
        key2 = timestamp
    ) {
        // produceState 的 block 跑在组合的协程上下文（Main）上。
        // 直接 decodeFile 一张全尺寸壁纸会让主线程停顿数百毫秒到数秒（ANR 风险），
        // 因此切到 IO，并按目标显示尺寸做下采样 —— 背景图不需要原始分辨率。
        value = if (isCustom) {
            withContext(Dispatchers.IO) {
                val file = BackgroundThemeManager.getWallpaperFile(context)
                if (!file.exists() || file.length() <= 0L) return@withContext null
                runCatching {
                    decodeWallpaper(file, 1080, 2400)?.asImageBitmap()
                }.logFailure("BackgroundTheme", "解码自定义壁纸").getOrNull()
            }
        } else {
            null
        }
    }

    val baseModifier = modifier
        .fillMaxSize()
        .background(scheme.background)

    Box(modifier = baseModifier) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap!!,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        if (customBitmap != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                scheme.surface.copy(alpha = 0.82f),
                                scheme.surface.copy(alpha = 0.68f),
                                scheme.surface.copy(alpha = 0.80f)
                            )
                        )
                    )
            )
        }
        if (customBitmap != null) AtlasAmbientLight(Modifier.fillMaxSize())
    }
}

@Composable
private fun AtlasAmbientLight(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    Canvas(modifier = modifier) {
        val accentAlpha = if (isDark) 0.12f else 0.075f
        val neutralAlpha = if (isDark) 0.055f else 0.05f

        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    scheme.primary.copy(alpha = accentAlpha),
                    Color.Transparent,
                    scheme.onSurface.copy(alpha = neutralAlpha)
                ),
                start = Offset(size.width * 0.92f, 0f),
                end = Offset(size.width * 0.08f, size.height)
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    scheme.surfaceContainerHighest.copy(alpha = neutralAlpha),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.08f, size.height * 0.72f),
                radius = size.maxDimension * 0.72f
            )
        )
    }
}
