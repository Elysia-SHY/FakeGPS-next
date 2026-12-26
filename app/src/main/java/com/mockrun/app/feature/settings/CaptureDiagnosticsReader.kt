package com.mockrun.app.feature.settings

import android.Manifest.permission
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Process
import com.mockrun.app.BuildConfig
import com.mockrun.app.core.location.fingerprint.BleCaptureTrace
import com.mockrun.app.hook.HookStateBridge
import com.mockrun.app.hook.XposedStatusHelper

/** Only passive, own-UID queries. No noteOp, scan, Root access or settings change. */
internal object CaptureDiagnosticsReader {
    private inline fun <T> readOr(fallback: T, read: () -> T): T =
        try { read() } catch (_: RuntimeException) { fallback }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun read(context: Context): CaptureDiagnostics {
        val perms = buildList {
            add(PermissionField.FINE to permission.ACCESS_FINE_LOCATION)
            add(PermissionField.COARSE to permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 31) {
                add(PermissionField.SCAN to permission.BLUETOOTH_SCAN)
                add(PermissionField.CONNECT to permission.BLUETOOTH_CONNECT)
            } else {
                add(PermissionField.LEGACY_BT to permission.BLUETOOTH)
                add(PermissionField.LEGACY_ADMIN to permission.BLUETOOTH_ADMIN)
            }
        }
        val permRows = perms.map { (field, permissionName) ->
            val grant = readOr(Grant.UNKNOWN) {
                if (context.checkSelfPermission(permissionName) == PackageManager.PERMISSION_GRANTED) Grant.YES else Grant.NO
            }
            val mode = readOr(OpMode.UNKNOWN) {
                val op = AppOpsManager.permissionToOp(permissionName) ?: return@readOr OpMode.NOT_APPLICABLE
                val manager = context.getSystemService(AppOpsManager::class.java) ?: return@readOr OpMode.UNKNOWN
                when (manager.unsafeCheckOpRawNoThrow(op, Process.myUid(), context.packageName)) {
                    AppOpsManager.MODE_ALLOWED -> OpMode.ALLOWED
                    AppOpsManager.MODE_FOREGROUND -> OpMode.FOREGROUND
                    AppOpsManager.MODE_DEFAULT -> OpMode.DEFAULT
                    AppOpsManager.MODE_IGNORED -> OpMode.IGNORED
                    AppOpsManager.MODE_ERRORED -> OpMode.ERRORED
                    else -> OpMode.UNKNOWN
                }
            }
            PermissionReading(field, grant, mode)
        }
        val adapter = readOr(AdapterStatus.UNKNOWN) {
            val manager = context.getSystemService(BluetoothManager::class.java) ?: return@readOr AdapterStatus.NO_ADAPTER
            val bt = manager.adapter ?: return@readOr AdapterStatus.NO_ADAPTER
            // Public adapter state does not generally require CONNECT on API 31+.
            // A vendor that refuses the call is reported as restricted/unknown,
            // without inferring the switch is off or skipping the permission check.
            try {
                when (bt.state) {
                    BluetoothAdapter.STATE_ON -> AdapterStatus.ON
                    BluetoothAdapter.STATE_OFF -> AdapterStatus.OFF
                    BluetoothAdapter.STATE_TURNING_ON -> AdapterStatus.TURNING_ON
                    BluetoothAdapter.STATE_TURNING_OFF -> AdapterStatus.TURNING_OFF
                    else -> AdapterStatus.UNKNOWN
                }
            } catch (_: SecurityException) {
                val field = if (Build.VERSION.SDK_INT >= 31) PermissionField.CONNECT else PermissionField.LEGACY_BT
                if (permRows.first { it.field == field }.grant == Grant.NO) AdapterStatus.NO_CONNECT
                else AdapterStatus.UNKNOWN
            }
        }
        val location = readOr(SwitchStatus.UNKNOWN) {
            val lm = context.getSystemService(LocationManager::class.java) ?: return@readOr SwitchStatus.UNKNOWN
            if (lm.isLocationEnabled) SwitchStatus.ON else SwitchStatus.OFF
        }
        fun observation(f: () -> Boolean) = readOr(ModuleObservation.UNKNOWN) {
            if (f()) ModuleObservation.SEEN else ModuleObservation.NOT_SEEN
        }
        val ble = BleCaptureTrace.history().map { CaptureAttempt(it.stage.name, it.state, it.code, it.discoveredCount) }
        return CaptureDiagnostics(
            BuildConfig.VERSION_CODE, Build.VERSION.SDK_INT, permRows, adapter, location,
            observation { XposedStatusHelper.isModuleActive() }, observation { HookStateBridge.isSystemHookAlive() }, ble
        )
    }
}
