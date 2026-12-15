package com.mockrun.app.core.designsystem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

internal fun shouldRenderGlass(
    supported: Boolean,
    requested: Boolean,
    followPowerSaver: Boolean,
    powerSaverActive: Boolean
): Boolean = supported && requested && !(followPowerSaver && powerSaverActive)

@Composable
internal fun useLiquidGlass(): Boolean {
    val requested by AppAppearancePreferences.liquidGlassEnabled
    val followPowerSaver by AppAppearancePreferences.followPowerSaver
    val supported = GlassCapabilities.supportsBackdropBlur
    // Keep the stored switch intact while the system temporarily overrides it.
    val powerSaverActive = if (supported && requested && followPowerSaver) {
        val context = LocalContext.current
        val power = context.getSystemService(PowerManager::class.java)
        produceState(power.isPowerSaveMode, context) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    value = power.isPowerSaveMode
                }
            }
            ContextCompat.registerReceiver(
                context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            value = power.isPowerSaveMode
            awaitDispose { context.unregisterReceiver(receiver) }
        }.value
    } else false
    return shouldRenderGlass(supported, requested, followPowerSaver, powerSaverActive)
}
