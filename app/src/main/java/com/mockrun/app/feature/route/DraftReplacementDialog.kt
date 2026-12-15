package com.mockrun.app.feature.route

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

@Composable
internal fun DraftReplacementDialog(
    operation: String,
    isRestore: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (isRestore) "恢复上一个草稿？" else "保留当前路线草稿？") },
        text = {
            Text(
                if (isRestore) "恢复上一个草稿会替换刚修改的航点，并用掉这次恢复机会。"
                else "当前航点还未保存。继续「$operation」会替换草稿；可以在本次打开应用期间恢复一次。"
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(if (isRestore) "恢复草稿" else "继续替换") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("保留草稿") } }
    )
}
