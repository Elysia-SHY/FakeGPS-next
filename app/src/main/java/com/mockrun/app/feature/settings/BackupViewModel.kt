package com.mockrun.app.feature.settings

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mockrun.app.util.DiagnosticJournal
import com.mockrun.app.core.data.backup.BackupFailure
import com.mockrun.app.core.data.backup.BackupPreview
import com.mockrun.app.core.data.backup.BackupRepository
import com.mockrun.app.core.data.backup.RestoreJournal
import com.mockrun.app.core.data.backup.RestoreMode
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.FileNotFoundException

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface BackupAccess {
    fun repository(): BackupRepository
}

internal fun Context.backupRepository(): BackupRepository =
    EntryPointAccessors.fromApplication(applicationContext, BackupAccess::class.java).repository()

internal sealed interface BackupUi {
    data object Idle : BackupUi
    data class Busy(val label: String) : BackupUi
    data class Review(val uri: Uri, val preview: BackupPreview, val confirming: Boolean = false) : BackupUi
    data class Message(val title: String, val text: String, val relaunch: Boolean = false) : BackupUi
}

internal class BackupViewModel(app: Application) : AndroidViewModel(app) {
    private val repository by lazy { app.backupRepository() }
    var state by mutableStateOf<BackupUi>(BackupUi.Idle)
        private set

    fun dismiss() {
        val current = state
        if (current !is BackupUi.Busy && !(current is BackupUi.Message && current.relaunch)) {
            state = if (current is BackupUi.Review && current.confirming) current.copy(confirming = false)
                else BackupUi.Idle
        }
    }

    fun pickerFailed() {
        DiagnosticJournal.mark("BackupViewModel", "备份文件选择器未打开", "FAILED")
        state = BackupUi.Message("无法打开文件选择器", "请确认系统文件管理器可用，再重试。")
    }

    fun export(uri: Uri) = runOperation("正在备份并回读校验…", "备份未完成") {
        val report = repository.export(repository.document(uri))
        BackupUi.Message("备份已保存并校验",
            "${report.counts}\n已从所选位置回读，文件内容一致。\n\n换签名前，请再用「从文件恢复」核对预览，确认有另一份安全副本。")
    }

    fun preview(uri: Uri) = runOperation("正在校验备份…", "无法读取备份") {
        BackupUi.Review(uri, repository.preview(repository.document(uri)))
    }

    fun confirmReplacement() {
        val review = state as? BackupUi.Review ?: return
        state = review.copy(confirming = true)
    }

    fun restore(mode: RestoreMode) {
        val review = state as? BackupUi.Review ?: return
        if ((mode == RestoreMode.REPLACE_ALL) != review.confirming) return
        runOperation("正在恢复，请稍候…", "恢复未完成") {
            val result = repository.restore(repository.document(review.uri), review.preview, mode)
            if (result.replaced) BackupUi.Message("恢复完成",
                "${review.preview.summary.counts}\n已恢复备份中的偏好与壁纸设置。请重新进入应用以载入新数据。", true)
            else BackupUi.Message("记录已合并",
                "新增 ${result.written} 条，跳过 ${result.skipped} 条重复记录。本机设置和壁纸未改变。")
        }
    }

    private fun runOperation(label: String, errorTitle: String, action: suspend () -> BackupUi) {
        if (state is BackupUi.Busy) return
        state = BackupUi.Busy(label)
        val operations = when (errorTitle) {
            "备份未完成" -> "备份导出开始" to "备份导出结束"
            "无法读取备份" -> "备份校验开始" to "备份校验结束"
            else -> "备份恢复开始" to "备份恢复结束"
        }
        DiagnosticJournal.mark("BackupViewModel", operations.first, "REQUESTED")
        viewModelScope.launch {
            state = try {
                action().also { DiagnosticJournal.mark("BackupViewModel", operations.second, "OK") }
            } catch (e: CancellationException) {
                DiagnosticJournal.mark("BackupViewModel", operations.second, "CANCELLED")
                throw e
            } catch (e: Exception) {
                DiagnosticJournal.mark("BackupViewModel", operations.second, "FAILED", error = e)
                // No path, coordinates, provider output, document contents or exception text in UI/logs.
                val pending = RestoreJournal.pending(getApplication())
                val reason = when {
                    pending -> "上次操作被中断。请重新进入应用完成安全恢复；不要卸载或清除数据。"
                    e is BackupFailure -> e.explanation
                    e is SecurityException || e is FileNotFoundException -> "文件不可用或访问授权已失效，请重新选择文件。"
                    e is SQLiteFullException -> "设备存储空间不足，请释放空间后再试。"
                    errorTitle == "备份未完成" -> "请检查可用空间、已保存的数据与目标位置读写权限。未验证成功前请勿卸载。"
                    else -> "请确认文件完整、版本兼容，并留出足够空间。本机数据未被替换。"
                }
                BackupUi.Message(errorTitle, reason, pending)
            }
        }
    }
}
