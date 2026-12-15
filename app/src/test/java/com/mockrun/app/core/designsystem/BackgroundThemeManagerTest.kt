package com.mockrun.app.core.designsystem

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class BackgroundThemeManagerTest {
    private val manager = BackgroundThemeManager
    private lateinit var context: Context
    private val target get() = manager.getWallpaperFile(context)
    private val previous = byteArrayOf(11, 22, 33, 44)

    @Before
    fun seedExistingWallpaper() {
        context = ApplicationProvider.getApplicationContext()
        target.writeBytes(previous)
        context.getSharedPreferences("fake_gps_ui_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("bg_has_custom_wallpaper", true).commit()
        manager.initialize(context)
    }

    private fun png(): ByteArray {
        val pixels = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        return try {
            pixels.eraseColor(Color.CYAN)
            ByteArrayOutputStream().use {
                check(pixels.compress(Bitmap.CompressFormat.PNG, 100, it))
                it.toByteArray()
            }
        } finally {
            pixels.recycle()
        }
    }

    private fun checkClean() {
        assertTrue(context.filesDir.listFiles().orEmpty().none { it.name.endsWith(".pending") })
    }

    private fun checkPrevious(timestamp: Long) {
        assertArrayEquals(previous, target.readBytes())
        assertEquals(timestamp, manager.customWallpaperTimestamp.longValue)
        assertTrue(manager.hasCustomWallpaper.value)
        checkClean()
    }

    @Test
    fun unavailableAndEmptyStreamsCannotReuseThePreviousFileAsSuccess() = runBlocking {
        val timestamp = manager.customWallpaperTimestamp.longValue
        assertFalse(manager.importWallpaper(context) { null })
        assertFalse(manager.importWallpaper(context) { ByteArray(0).inputStream() })
        checkPrevious(timestamp)
    }

    @Test
    fun aNonImageOrInterruptedStreamLeavesTheOldWallpaperIntact() = runBlocking {
        val timestamp = manager.customWallpaperTimestamp.longValue
        assertFalse(manager.importWallpaper(context) { "not an image".byteInputStream() })
        val failed = object : InputStream() {
            var reads = 0
            override fun read(): Int = throw IOException("interrupted")
            override fun read(buffer: ByteArray, off: Int, len: Int): Int {
                if (reads++ > 0) throw IOException("interrupted")
                buffer[off] = 4
                return 1
            }
        }
        assertFalse(manager.importWallpaper(context) { failed })
        checkPrevious(timestamp)
    }

    @Test
    fun cancellationIsPropagatedAndStagingIsDiscarded() = runBlocking {
        val timestamp = manager.customWallpaperTimestamp.longValue
        var cancelled = false
        try {
            manager.importWallpaper(context) {
                object : InputStream() {
                    override fun read(): Int = throw CancellationException("test")
                }
            }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        checkPrevious(timestamp)
    }

    @Test
    fun validSyntheticImageReplacesOldBytesAndSurvivesReinitialization() = runBlocking {
        val bytes = png()
        val chosen = context.cacheDir.resolve("selected.png").apply { writeBytes(bytes) }
        val timestamp = manager.customWallpaperTimestamp.longValue
        assertTrue(manager.setCustomWallpaper(context, Uri.fromFile(chosen)))
        assertTrue(manager.customWallpaperTimestamp.longValue > timestamp)
        manager.initialize(context)
        assertTrue(manager.hasCustomWallpaper.value)
        assertArrayEquals(bytes, target.readBytes())
        checkClean()
    }

    @Test
    fun clearingDuringImportCannotResurrectTheOldRequest() = runBlocking {
        val entered = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val bytes = png()
        val attempt = async(Dispatchers.Default) {
            manager.importWallpaper(context) {
                entered.countDown()
                check(resume.await(10, TimeUnit.SECONDS))
                bytes.inputStream()
            }
        }
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            manager.clearCustomWallpaper(context)
        } finally {
            resume.countDown()
        }
        assertFalse(attempt.await())
        manager.initialize(context)
        assertFalse(manager.hasCustomWallpaper.value)
        assertFalse(target.exists())
        checkClean()
    }

    @Test
    fun downsamplingHandlesOddLargeAndInvalidDimensions() {
        assertEquals(1, manager.calculateInSampleSize(800, 900, 1080, 2400))
        assertEquals(4, manager.calculateInSampleSize(2161, 2000, 1080, 2400))
        assertEquals(1, manager.calculateInSampleSize(200, 300, 0, 0))
        assertEquals(1 shl 30, manager.calculateInSampleSize(Int.MAX_VALUE, 1, 1, 1))
    }
}

