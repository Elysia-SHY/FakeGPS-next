package com.mockrun.app.feature.route

import android.widget.Toast
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.mockrun.app.ui.viewmodel.MapViewModel

/** Map, library and route picker all report completion only after the database write. */
@Composable
internal fun rememberGpxPickerLauncher(
    mapViewModel: MapViewModel,
    onImported: () -> Unit = {}
): ManagedActivityResultLauncher<Array<String>, Uri?> {
    val context = LocalContext.current.applicationContext
    val latestOnImported by rememberUpdatedState(onImported)
    return rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            mapViewModel.importGpx(context, uri, "导入GPX路线", onFailure = { message ->
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }) { count ->
                Toast.makeText(context, "已导入 GPX 路线（$count 个点）", Toast.LENGTH_SHORT).show()
                latestOnImported()
            }
        }
    }
}
