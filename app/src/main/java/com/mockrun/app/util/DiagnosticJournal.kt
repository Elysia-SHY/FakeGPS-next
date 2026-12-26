package com.mockrun.app.util

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Application-process only. Default privacy is enforced at capture, not just at export.
 * Structured records survive restarts in noBackupFilesDir; optional raw detail is session-only.
 * Neither an injected process nor a third-party application's logcat is read. */
internal object DiagnosticJournal {
    const val CAPACITY = 320
    private const val MAX_BYTES = 300_000
    private val lock = Any()
    private val diskLock = Any()
    private val records = ArrayDeque<JournalEntry>()
    private val writer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "diagnostic-journal").apply { isDaemon = true } }
    @Volatile private var file: AtomicFile? = null
    @Volatile private var ready = false
    @Volatile var privacyProtected = true
        private set
    @Volatile private var diskHealthy = true
    private var run = 0
    private var started = 0L
    private var pending = false

    fun initialize(context: Context) {
        if (ready || Application.getProcessName() != context.packageName) return
        try {
            synchronized(lock) {
                if (ready) return
                val target = AtomicFile(File(context.noBackupFilesDir, "diagnostic-journal-v2.json"))
                file = target
                if (target.baseFile.exists()) {
                    try {
                        require(target.baseFile.length() <= MAX_BYTES)
                        val json = JSONArray(target.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() })
                        for (i in (json.length() - CAPACITY).coerceAtLeast(0) until json.length()) {
                            JournalEntry.decode(json.getJSONObject(i))?.takeUnless {
                                SafeJournalPolicy.moduleRelated(it.component, it.operation)
                            }?.let(records::addLast)
                        }
                    } catch (_: Exception) { diskHealthy = false; records.clear() }
                }
                run = ((records.maxOfOrNull { it.run } ?: 0) + 1).coerceAtMost(1_000_000)
                started = SystemClock.elapsedRealtime()
                privacyProtected = true
                ready = true
            }
            mark("MockRunApp", "应用启动", "OK")
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            if (previous != null) Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                try { mark("MockRunApp", "未捕获异常", "FAILED", error = error); flush() }
                catch (_: Throwable) { /* Diagnostics must never block normal crash reporting. */ }
                finally { previous.uncaughtException(thread, error) }
            }
        } catch (_: Exception) { diskHealthy = false }
    }

    /** Explicit opt-in lasts only until this process closes. Switching protection back on erases raw details. */
    fun setPrivacyProtected(protected: Boolean) {
        synchronized(lock) {
            privacyProtected = protected
            if (protected) {
                val safe = records.filterNot { SafeJournalPolicy.moduleRelated(it.component, it.operation) }
                    .map { it.copy(detail = null) }
                records.clear(); records.addAll(safe)
            }
        }
        mark("DiagnosticJournal", if (privacyProtected) "隐私保护已开启" else "详细日志已由用户开启", "OK")
    }

    fun clear() {
        synchronized(diskLock) { synchronized(lock) { records.clear() }; flush() }
    }

    fun snapshot(): JournalSnapshot = synchronized(lock) {
        JournalSnapshot(records.toList(), privacyProtected, diskHealthy)
    }

    /** Called only after Diag's existing rate limiter; never forwards raw text to logcat. */
    fun capture(tag: String, msg: String, level: String, error: Throwable?): String {
        val component = SafeJournalPolicy.component(tag)
        val operation = SafeJournalPolicy.operation(msg)
        val type = SafeJournalPolicy.errorTypes(error)
        val site = if (ready) SafeJournalPolicy.sites(error?.stackTrace ?: Throwable().stackTrace) else emptyList()
        append(component, operation, level, null, null, type, site) { SafeJournalPolicy.extendedDetail(msg, error) }
        if ((!ready || privacyProtected) && SafeJournalPolicy.moduleRelated(component, operation)) {
            return "[诊断] 模块相关事件（隐私保护）"
        }
        return "[$component] $operation" + if (type.isNotEmpty()) " :: ${type.joinToString(" → ")}" else ""
    }

    /** Explicit operation states use a fixed vocabulary and finite aggregate counts only. */
    fun mark(component: String, operation: String, result: String, count: Int? = null, error: Throwable? = null) {
        if (!ready) return
        try {
            append(SafeJournalPolicy.component(component), SafeJournalPolicy.exactOperation(operation),
                if (result in setOf("FAILED", "ACCESS_RESTRICTED", "PERMISSION_DENIED")) "WARN" else "INFO",
                SafeJournalPolicy.status(result), SafeJournalPolicy.count(count), SafeJournalPolicy.errorTypes(error),
                if (error == null) emptyList() else SafeJournalPolicy.sites(error.stackTrace)) {
                error?.let { SafeJournalPolicy.extendedDetail("", it) }
            }
        } catch (_: Throwable) { /* Diagnostic failure cannot change an application operation. */ }
    }

    private fun append(component: String, operation: String, level: String, result: String?, count: Int?, errors: List<String>, sites: List<String>, detailProducer: () -> String?) {
        if (!ready) return
        synchronized(lock) {
            if (privacyProtected && SafeJournalPolicy.moduleRelated(component, operation)) return
            if (records.size >= CAPACITY) records.removeFirst()
            records.addLast(JournalEntry(run, (SystemClock.elapsedRealtime() - started).coerceIn(0L, 86_400_000L * 365),
                SafeJournalPolicy.level(level), component, operation, result, count, errors, sites,
                if (privacyProtected) null else detailProducer()))
            if (!pending) {
                pending = true
                writer.schedule({ synchronized(lock) { pending = false }; flush() }, 500, TimeUnit.MILLISECONDS)
            }
        }
    }

    private fun flush() = synchronized(diskLock) {
        val target = file ?: return@synchronized
        try {
            val encoded = synchronized(lock) { JSONArray(records.filterNot {
                SafeJournalPolicy.moduleRelated(it.component, it.operation)
            }.map { it.encode() }).toString().toByteArray(Charsets.UTF_8) }
            require(encoded.size <= MAX_BYTES)
            val stream = target.startWrite()
            try { stream.write(encoded); target.finishWrite(stream); diskHealthy = true }
            catch (e: Exception) { target.failWrite(stream); throw e }
        } catch (_: Exception) { diskHealthy = false }
    }
}

internal data class JournalEntry(
    val run: Int, val elapsedMs: Long, val level: String, val component: String, val operation: String,
    val result: String?, val count: Int?, val exceptions: List<String>, val sites: List<String>, val detail: String? = null
) {
    // Never put the optional raw detail on disk, regardless of preference.
    fun encode() = JSONObject().apply {
        put("run", run); put("elapsed", elapsedMs); put("level", level); put("component", component)
        put("operation", operation); put("result", result ?: JSONObject.NULL); put("count", count ?: JSONObject.NULL)
        put("exceptions", JSONArray(exceptions)); put("sites", JSONArray(sites))
    }
    fun line(includeSensitive: Boolean): String = buildString {
        append("会话 ").append(run).append(" +").append(elapsedMs / 1000).append('.').append((elapsedMs % 1000).toString().padStart(3, '0'))
        append("s [").append(level).append("] ").append(component).append(" / ").append(operation)
        result?.let { append(" | 状态=").append(it) }
        count?.let { append(" | 数量=").append(it) }
        if (exceptions.isNotEmpty()) append(" | 异常=").append(exceptions.joinToString(" → "))
        if (sites.isNotEmpty()) append(" | 调用点=").append(sites.joinToString(" → "))
        if (includeSensitive && !detail.isNullOrBlank()) append("\n  可选原始细节：").append(detail)
    }
    companion object {
        fun decode(o: JSONObject): JournalEntry? = runCatching {
            val run = o.getInt("run").takeIf { it in 1..1_000_000 } ?: return null
            val elapsed = o.getLong("elapsed").takeIf { it in 0L..86_400_000L * 365 } ?: return null
            val component = SafeJournalPolicy.component(o.getString("component"))
            val op = SafeJournalPolicy.exactOperation(o.getString("operation"))
            fun strings(k: String, max: Int, validate: (String) -> Boolean): List<String> {
                val a = o.optJSONArray(k) ?: return emptyList()
                return (0 until a.length().coerceAtMost(max)).map { a.getString(it) }.filter(validate)
            }
            JournalEntry(run, elapsed, SafeJournalPolicy.level(o.getString("level")), component, op,
                if (o.isNull("result")) null else SafeJournalPolicy.status(o.optString("result")),
                if (o.isNull("count")) null else SafeJournalPolicy.count(o.optInt("count", -1)),
                strings("exceptions", 3, SafeJournalPolicy::validError), strings("sites", 4, SafeJournalPolicy::validSite))
        }.getOrNull()
    }
}

internal data class JournalSnapshot(val entries: List<JournalEntry>, val privacyProtected: Boolean, val diskHealthy: Boolean) {
    fun render(includeModule: Boolean, detailed: Boolean = !privacyProtected) = buildString {
        appendLine("【通用应用日志 · 最近 ${entries.size}/${DiagnosticJournal.CAPACITY} 条】")
        appendLine("相对会话时间；应用私有目录滚动保存脱敏事件。${if (diskHealthy) "本地记录可用" else "本地存储异常，可能只有内存记录"}。")
        appendLine(if (privacyProtected) "隐私保护：开启；不生成可选原始细节。" else "隐私保护：关闭；原始细节仅本次会话内存，请勿公开上传含敏感内容的报告。")
        appendLine("仅覆盖本应用进程、非系统全量日志。重复事件受限流限制。")
        val visible = entries.filter { includeModule || !SafeJournalPolicy.moduleRelated(it.component, it.operation) }
        if (visible.isEmpty()) appendLine("暂无日志，复现故障后刷新。")
        else visible.forEach { appendLine(it.line(detailed && !privacyProtected)) }
    }
}
