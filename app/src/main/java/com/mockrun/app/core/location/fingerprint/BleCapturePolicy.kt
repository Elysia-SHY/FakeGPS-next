package com.mockrun.app.core.location.fingerprint

import android.Manifest

/** Only foreground collection. A location fingerprint cannot assert neverForLocation. */
internal object BleCapturePolicy {
    fun scanPermissions(sdk: Int): List<String> = if (sdk >= 31) {
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.ACCESS_FINE_LOCATION)
    } else {
        listOf(Manifest.permission.BLUETOOTH, Manifest.permission.BLUETOOTH_ADMIN, Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun pairedPermission(sdk: Int): String =
        if (sdk >= 31) Manifest.permission.BLUETOOTH_CONNECT else Manifest.permission.BLUETOOTH

    // API 31+ needs FINE and COARSE in the same location request (including upgrading approximate).
    fun requestForCapture(sdk: Int, hasBle: Boolean, hasBluetooth: Boolean, granted: (String) -> Boolean): List<String> = buildList {
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            if (sdk >= 31) add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (sdk >= 31 && hasBle && !granted(Manifest.permission.BLUETOOTH_SCAN)) add(Manifest.permission.BLUETOOTH_SCAN)
        if (sdk >= 31 && (hasBluetooth || hasBle) && !granted(Manifest.permission.BLUETOOTH_CONNECT)) add(Manifest.permission.BLUETOOTH_CONNECT)
    }

    fun afterSecurityFailure(permissionMissing: Boolean): SourceState =
        if (permissionMissing) SourceState.PERMISSION_DENIED else SourceState.ACCESS_RESTRICTED
}

/** Only enum values and the public framework's scan failure number can reach shared diagnostics. */
internal enum class BleStage { PERMISSIONS, HARDWARE, LOCATION_SWITCH, RADIO, SCANNER, START, CALLBACK, STOP, WINDOW }

internal data class BleObservation(
    val stage: BleStage,
    val state: SourceState,
    val code: Int? = null,
    val discoveredCount: Int? = null
)

internal object BleCaptureTrace {
    private val outcomes = ArrayDeque<BleObservation>(6)
    val latest: BleObservation? get() = synchronized(outcomes) { outcomes.lastOrNull() }
    fun history(): List<BleObservation> = synchronized(outcomes) { outcomes.toList() }
    fun record(outcome: BleObservation) = synchronized(outcomes) {
        if (outcomes.size == 6) outcomes.removeFirst()
        outcomes.addLast(outcome)
    }
}
