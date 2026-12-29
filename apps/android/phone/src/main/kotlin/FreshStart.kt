package io.github.kemurixd.lurk.android.phone

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.kemurixd.lurk.feature.common.startsFresh

private const val HERE = -1L

/**
 * Starts over when the viewer comes back after a long time away with nothing playing. [now] is a clock that counts
 * while the device sleeps. The time of leaving is saved with the screen, so it also counts when the system closed the
 * app in between. [onFresh] is for whatever else has to go back to its start.
 */
@Composable
fun FreshStart(
    places: PhonePlaces,
    playing: () -> Boolean,
    now: () -> Long,
    onFresh: () -> Unit = {},
) {
    var leftAt by rememberSaveable { mutableStateOf(HERE) }
    val isPlaying by rememberUpdatedState(playing)
    val time by rememberUpdatedState(now)
    val fresh by rememberUpdatedState(onFresh)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { leftAt = time() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (leftAt != HERE && startsFresh(time() - leftAt, isPlaying())) {
            places.startOver()
            fresh()
        }
        leftAt = HERE
    }
}
