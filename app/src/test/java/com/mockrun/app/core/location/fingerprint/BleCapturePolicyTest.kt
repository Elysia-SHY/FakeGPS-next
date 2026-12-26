package com.mockrun.app.core.location.fingerprint

import android.Manifest.permission.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BleCapturePolicyTest {
    private class Driver(
        val startAction: (BleSink) -> Unit = {},
        val stopAction: () -> Unit = {}
    ) : BleScanDriver {
        var stops = 0
        lateinit var callback: BleSink
        override fun start(sink: BleSink) { callback = sink; startAction(sink) }
        override fun stop() { stops++; stopAction() }
    }
    private fun scan(driver: Driver, missing: () -> Boolean = { false }) = runBlocking {
        scanBleWindow(driver, 1, 5, missing)
    }
    private fun beacon(key: String, rssi: Int) = BleBeacon(key, null, rssi, "")

    @Test fun modernScanDoesNotDependOnConnectButLocationIsRequired() {
        assertEquals(setOf(BLUETOOTH_SCAN, ACCESS_FINE_LOCATION), BleCapturePolicy.scanPermissions(37).toSet())
        assertEquals(BLUETOOTH_CONNECT, BleCapturePolicy.pairedPermission(37))
        assertEquals(listOf(BLUETOOTH_CONNECT), BleCapturePolicy.requestForCapture(37, true, true) { it != BLUETOOTH_CONNECT })
    }
    @Test fun legacyRequestsLocationButNoModernOrNormalPermissions() {
        assertEquals(listOf(ACCESS_FINE_LOCATION), BleCapturePolicy.requestForCapture(30, true, true) { false })
        assertEquals(setOf(BLUETOOTH, BLUETOOTH_ADMIN, ACCESS_FINE_LOCATION), BleCapturePolicy.scanPermissions(30).toSet())
    }
    @Test fun approximateUpgradeRequestsBothLocationPermissions() {
        val granted = setOf(ACCESS_COARSE_LOCATION, BLUETOOTH_SCAN, BLUETOOTH_CONNECT)
        assertEquals(setOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION),
            BleCapturePolicy.requestForCapture(31, true, true, granted::contains).toSet())
    }
    @Test fun noBluetoothHardwareRequestsNoNearbyAccess() {
        assertTrue(BleCapturePolicy.requestForCapture(34, false, false) { it == ACCESS_FINE_LOCATION }.isEmpty())
        assertEquals(listOf(BLUETOOTH_CONNECT), BleCapturePolicy.requestForCapture(34, false, true) { it == ACCESS_FINE_LOCATION })
    }
    @Test fun allGrantedDoesNotPrompt() {
        assertTrue(BleCapturePolicy.requestForCapture(34, true, true) { true }.isEmpty())
    }
    @Test fun refusedWithGrantsIsNotLabeledMissing() {
        val d = Driver({ throw SecurityException("sensitive text") })
        val r = scan(d)
        assertEquals(BleObservation(BleStage.START, SourceState.ACCESS_RESTRICTED), r.result)
        assertFalse(r.toString().contains("sensitive"))
        assertEquals(1, d.stops)
    }
    @Test fun revokedDuringCollectionIsPermissionDenied() {
        val d = Driver({ throw SecurityException() })
        assertEquals(BleObservation(BleStage.START, SourceState.PERMISSION_DENIED), scan(d) { true }.result)
        assertEquals(SourceState.PERMISSION_DENIED, scan(Driver()) { true }.result.state)
    }
    @Test fun frameworkFailuresKeepStageAndCodeAndNeverRetry() {
        for (code in listOf(1, 2, 3, 4, 5, 6, 72)) {
            val d = Driver({ it.found(beacon("synthetic", -52)); it.failed(code) })
            val r = scan(d)
            assertEquals(BleObservation(BleStage.CALLBACK, SourceState.FAILED, code), r.result)
            assertTrue(r.items.isEmpty())
            assertEquals(1, d.stops)
        }
    }
    @Test fun callbacksWithSecurityFailureAndMidScanRevocationAreDifferent() {
        val d = Driver({ it.callbackException(true) })
        assertEquals(SourceState.ACCESS_RESTRICTED, scan(d).result.state)
        assertEquals(SourceState.PERMISSION_DENIED, scan(d) { true }.result.state)
        assertEquals(SourceState.FAILED, scan(Driver({ it.callbackException(false) })).result.state)
    }
    @Test fun stopFailureDoesNotYieldSuccessOrHideEarlierFailure() {
        val d = Driver({ it.found(beacon("synthetic", -52)) }, { throw SecurityException() })
        assertEquals(BleObservation(BleStage.STOP, SourceState.ACCESS_RESTRICTED), scan(d).result)
        val two = Driver({ it.failed(6) }, { throw IllegalStateException() })
        assertEquals(BleObservation(BleStage.CALLBACK, SourceState.FAILED, 6), scan(two).result)
    }
    @Test fun noBroadcastIsUnconfirmedAndLateReportsAreIgnored() {
        val d = Driver()
        val r = scan(d)
        d.callback.found(beacon("synthetic", -22))
        d.callback.failed(6)
        assertEquals(BleObservation(BleStage.WINDOW, SourceState.NO_BROADCAST), r.result)
        assertTrue(r.items.isEmpty()); assertEquals(0, r.discovered)
    }
    @Test fun validBroadcastsAreDeduplicatedAndStrongestIsReturned() {
        val r = scan(Driver({
            it.found(beacon("A", -77)); it.found(beacon("B", -62)); it.found(beacon("A", -48))
        }))
        assertEquals(BleObservation(BleStage.WINDOW, SourceState.OK), r.result)
        assertEquals(2, r.discovered)
        assertEquals(listOf(beacon("A", -48)), r.items)
    }
    @Test fun cancellationStopsExactlyOnceAndDoesNotBecomeFailure() = runBlocking {
        val d = Driver()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { scanBleWindow(d, 1, 60_000) { false } }
        job.cancelAndJoin()
        assertTrue(job.isCancelled); assertEquals(1, d.stops)
    }
    @Test fun traceKeepsOnlySixTypedOutcomes() {
        repeat(8) { BleCaptureTrace.record(BleObservation(BleStage.CALLBACK, SourceState.FAILED, it)) }
        assertEquals((2..7).toList(), BleCaptureTrace.history().map { it.code })
        assertEquals(7, BleCaptureTrace.latest?.code)
    }
}
