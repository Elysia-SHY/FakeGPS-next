package com.mockrun.app.core.location.fingerprint

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

internal data class BleCaptureResult(
    val result: BleObservation,
    val items: List<BleBeacon> = emptyList(),
    val discovered: Int = 0
)

internal interface BleSink {
    fun found(beacon: BleBeacon)
    fun failed(code: Int)
    fun callbackException(security: Boolean)
}

internal interface BleScanDriver {
    fun start(sink: BleSink)
    fun stop()
}

/** One foreground collection; never retry a throttled scan. No late callbacks can change a frozen result. */
internal suspend fun scanBleWindow(
    driver: BleScanDriver,
    maxItems: Int,
    durationMs: Long,
    missingScanPermission: () -> Boolean
): BleCaptureResult {
    val lock = Any()
    val found = LinkedHashMap<String, BleBeacon>()
    val ended = CompletableDeferred<Unit>()
    var open = true
    var fault: BleObservation? = null
    fun failure(stage: BleStage, security: Boolean) = BleObservation(
        stage, if (security) BleCapturePolicy.afterSecurityFailure(missingScanPermission()) else SourceState.FAILED
    )
    fun fail(value: BleObservation) = synchronized(lock) {
        if (open && fault == null) { fault = value; ended.complete(Unit) }
    }
    val sink = object : BleSink {
        override fun found(beacon: BleBeacon) = synchronized(lock) {
            if (open && fault == null && (found[beacon.address]?.rssi ?: Int.MIN_VALUE) < beacon.rssi) {
                found[beacon.address] = beacon
            }
        }
        override fun failed(code: Int) = fail(BleObservation(BleStage.CALLBACK, SourceState.FAILED, code))
        override fun callbackException(security: Boolean) = fail(failure(BleStage.CALLBACK, security))
    }
    var stopFault: BleObservation? = null
    try {
        driver.start(sink)
        withTimeoutOrNull(durationMs) { ended.await() }
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (e: RuntimeException) {
        fail(failure(BleStage.START, e is SecurityException))
    } finally {
        synchronized(lock) { open = false }
        try { driver.stop() }
        catch (cancel: CancellationException) { throw cancel }
        catch (e: RuntimeException) { stopFault = failure(BleStage.STOP, e is SecurityException) }
    }
    return synchronized(lock) {
        val error = fault ?: stopFault
        when {
            error != null -> BleCaptureResult(error)
            missingScanPermission() -> BleCaptureResult(BleObservation(BleStage.WINDOW, SourceState.PERMISSION_DENIED))
            found.isEmpty() -> BleCaptureResult(BleObservation(BleStage.WINDOW, SourceState.NO_BROADCAST))
            else -> BleCaptureResult(BleObservation(BleStage.WINDOW, SourceState.OK),
                found.values.sortedByDescending { it.rssi }.take(maxItems), found.size)
        }
    }
}
