package io.github.kemurixd.lurk.android.common.app.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView

/**
 * The stream that a window shows: the open one, and on the way back to the lists still the one that was open last, as
 * it was then.
 */
@Stable
class ShownStream {
    /** Null until there is a stream. */
    var state by mutableStateOf<WatchUiState?>(null)
        private set

    /** Goes up with every stream that is opened anew. */
    private var number by mutableIntStateOf(0)

    private var isOn = false

    private var picturedAs by mutableStateOf<Any?>(null)

    /** Another one for every stream, and for the same one opened again. */
    val id: Any? get() = state?.stream?.let { number to it.key }

    /** Whether it has shown a picture since it was opened. */
    var hasPicture: Boolean
        get() = picturedAs != null && picturedAs == id
        set(value) {
            picturedAs = if (value) id else null
        }

    /** Whether that picture can be seen, and no preview in its place. */
    val hasVideo: Boolean
        get() = hasPicture && state?.view != WatchView.WONT_PLAY && state?.view != WatchView.ENDED

    /** A stream has been asked for. What the player says of the one before it doesn't count any more. */
    fun opens() {
        number++
        isOn = false
        state = null
    }

    /** Takes in what the player says. Returns false when the stream that was on has been closed. */
    fun show(next: WatchUiState): Boolean {
        if (next.stream != null) {
            isOn = true
            state = next
            return true
        }
        val wasOn = isOn
        isOn = false
        return !wasOn
    }
}
