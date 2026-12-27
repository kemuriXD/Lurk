package io.github.kemurixd.lurk.android.phone.watch

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.kemurixd.lurk.feature.player.WatchIntent

/**
 * Tells the player when the app leaves the screen and when it is back. A window that is only made anew, such as after
 * a change of the system's text size, hasn't left; nor has one behind a dialog, which is paused but not stopped.
 */
@Composable
internal fun Presence(onIntent: (WatchIntent) -> Unit) {
    val send by rememberUpdatedState(onIntent)
    val activity = LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) send(WatchIntent.AppLeft)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { send(WatchIntent.AppReturned) }
}
