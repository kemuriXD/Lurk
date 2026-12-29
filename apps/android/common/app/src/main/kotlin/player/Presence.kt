package io.github.kemurixd.lurk.android.common.app.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.kemurixd.lurk.feature.player.WatchIntent

/**
 * Tells the player when the app leaves the screen, whether because the device goes to sleep, and when it is back. A
 * window that is only made anew, such as after a change of the system's text size, hasn't left; nor has one behind a
 * dialog, which is paused but not stopped.
 */
@Composable
fun Presence(onIntent: (WatchIntent) -> Unit) {
    val send by rememberUpdatedState(onIntent)
    val activity = LocalActivity.current
    val context = LocalContext.current.applicationContext
    // The device can also go to sleep later, for example after the Home button.
    val screenOff = remember(context) { ScreenOff(context) { send(WatchIntent.DeviceSleeps) } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) {
            if (context.getSystemService(PowerManager::class.java).isInteractive) {
                send(WatchIntent.AppLeft)
                screenOff.listen()
            } else {
                send(WatchIntent.DeviceSleeps)
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        screenOff.stop()
        send(WatchIntent.AppReturned)
    }
    DisposableEffect(screenOff) { onDispose { screenOff.stop() } }
}

private class ScreenOff(
    private val context: Context,
    private val onScreenOff: () -> Unit,
) : BroadcastReceiver() {
    private var listening = false

    fun listen() {
        if (listening) return
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        ContextCompat.registerReceiver(context, this, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        listening = true
    }

    fun stop() {
        if (!listening) return
        context.unregisterReceiver(this)
        listening = false
    }

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) = onScreenOff()
}
