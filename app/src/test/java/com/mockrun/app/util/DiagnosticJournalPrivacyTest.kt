package com.mockrun.app.util

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.json.JSONObject

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DiagnosticJournalPrivacyTest {
    private val sensitive = "latitude=31.279123 longitude=117.345678 MAC=01:02:03:04:05:06 /private/example.txt"
    private fun entry(detail: String? = sensitive) = JournalEntry(1, 1500, "WARN", "FingerprintCollector",
        "采集 BLE", "PERMISSION_DENIED", 0, listOf("SecurityException"), listOf("FingerprintCollector.kt:12"), detail)

    @Test fun defaultSafeOperationCannotEchoRuntimeDetails() {
        val raw = "Ignored invalid coordinates: lat=31.279123, lon=117.345678"
        val action = SafeJournalPolicy.operation(raw)
        assertTrue(action.contains("Ignored invalid coordinates"))
        assertFalse(action.contains("31.279123"))
        assertFalse(SafeJournalPolicy.operation(sensitive).contains(sensitive))
        assertEquals("Other", SafeJournalPolicy.component(sensitive))
    }

    @Test fun protectedReportNeverContainsRawDetailEvenIfRecordHasOne() {
        val report = JournalSnapshot(listOf(entry()), true, true).render(false, detailed = true)
        assertFalse(report.contains(sensitive))
        assertTrue(report.contains("PERMISSION_DENIED"))
        assertTrue(report.contains("SecurityException"))
        assertTrue(report.contains("FingerprintCollector.kt:12"))
    }

    @Test fun explicitSessionOptInShowsDetailButNeverPersistsIt() {
        val item = entry()
        assertTrue(JournalSnapshot(listOf(item), false, true).render(true).contains(sensitive))
        val persisted = item.encode().toString()
        assertFalse(persisted.contains(sensitive))
        assertFalse(persisted.contains("detail"))
        val restored = JournalEntry.decode(JSONObject(persisted))!!
        assertNull(restored.detail)
        assertTrue(restored.line(true).contains("PERMISSION_DENIED"))
        assertFalse(restored.line(true).contains(sensitive))
    }

    @Test fun restoredRecordCannotExportForgedFreeText() {
        val forged = entry().encode().apply {
            put("component", sensitive); put("operation", sensitive); put("result", sensitive)
            put("detail", sensitive); put("sites", org.json.JSONArray(listOf(sensitive, "FingerprintCollector.kt:8")))
        }
        val output = JournalEntry.decode(forged)!!.line(true)
        assertFalse(output.contains(sensitive))
        assertTrue(output.contains("FingerprintCollector.kt:8"))
    }

    @Test fun credentialLikeContentAlwaysSuppressed() {
        val raw = SafeJournalPolicy.extendedDetail("Authorization: Bearer very-private", null)!!
        assertFalse(raw.contains("very-private"))
        val error = java.io.IOException("password=should-never-export")
        assertFalse(SafeJournalPolicy.extendedDetail("failed", error)!!.contains("should-never-export"))
        assertEquals(listOf("IOException"), SafeJournalPolicy.errorTypes(error))
    }

    @Test fun moduleRelatedActivityExcludedWithoutOptIn() {
        val hook = entry().copy(component = "HookState", operation = "路线启动请求", detail = null)
        assertFalse(JournalSnapshot(listOf(hook), true, true).render(false).contains("HookState"))
        assertTrue(JournalSnapshot(listOf(hook), false, true).render(true).contains("HookState"))
    }
}
