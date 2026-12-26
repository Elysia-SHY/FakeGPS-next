package com.mockrun.app.feature.settings

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DiagnosticDocumentTest {
    @Test fun userMustChooseAnOpenableLocalTextDocument() {
        val app = RuntimeEnvironment.getApplication()
        val intent = LocalDiagnosticDocument.createIntent(app, "FakeGPS-next-diagnostics.txt")
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.action)
        assertEquals("text/plain", intent.type)
        assertEquals("FakeGPS-next-diagnostics.txt", intent.getStringExtra(Intent.EXTRA_TITLE))
        assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
        assertTrue(intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false))
        assertNull(intent.data)
        assertFalse(intent.hasExtra(Intent.EXTRA_TEXT))
    }

    @Test fun canceledAndNonContentDestinationsAreIgnored() {
        val destination = Uri.parse("content://com.android.externalstorage.documents/document/test")
        assertEquals(destination, LocalDiagnosticDocument.parseResult(Activity.RESULT_OK, Intent().setData(destination)))
        assertNull(LocalDiagnosticDocument.parseResult(Activity.RESULT_CANCELED, Intent().setData(destination)))
        assertNull(LocalDiagnosticDocument.parseResult(Activity.RESULT_OK, Intent().setData(Uri.parse("https://example.invalid/"))))
        assertNull(LocalDiagnosticDocument.parseResult(Activity.RESULT_OK, null))
    }
}
