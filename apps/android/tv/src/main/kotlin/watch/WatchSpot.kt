package io.github.kemurixd.lurk.android.tv.watch

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.requestFocus
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import io.github.kemurixd.lurk.android.common.ui.Press
import io.github.kemurixd.lurk.android.common.ui.pressed

/** What can have the focus while a stream is open. */
internal sealed interface WatchSpot {
    /** The picture itself, while there is nothing on it to press. */
    data object Picture : WatchSpot

    data object PlayPause : WatchSpot

    data object BackToLive : WatchSpot

    data object Chat : WatchSpot

    data object Switch : WatchSpot

    /** The button of a message. */
    data object Answer : WatchSpot

    /** What dismisses a notice in chat. */
    data class Notice(
        val id: String,
    ) : WatchSpot

    /** A channel to switch to. */
    data class Tile(
        val id: String,
    ) : WatchSpot
}

internal val WatchSpot.tag: String
    get() =
        when (this) {
            WatchSpot.Picture -> "picture"
            WatchSpot.PlayPause -> "play or pause"
            WatchSpot.BackToLive -> "back to live"
            WatchSpot.Chat -> "chat"
            WatchSpot.Switch -> "switch"
            WatchSpot.Answer -> "answer"
            is WatchSpot.Notice -> "notice $id"
            is WatchSpot.Tile -> "tile $id"
        }

/** Everything but the picture shows that it is held down. */
private fun Modifier.givingWay(
    spot: WatchSpot,
    remote: WatchRemote,
): Modifier =
    when (spot) {
        WatchSpot.Picture -> this
        is WatchSpot.Tile -> pressed(spot, Press.CARD) { remote.pressed == spot }
        else -> pressed(spot, Press.BUTTON) { remote.pressed == spot }
    }

/** Tells the system where [remote] has the focus, so that a screen reader follows along and can move it and press. */
internal fun Modifier.watchSpot(
    spot: WatchSpot,
    remote: WatchRemote,
): Modifier =
    givingWay(spot, remote).testTag(spot.tag).semantics(mergeDescendants = true) {
        focused = remote.hasFocus(spot)
        role = Role.Button
        requestFocus {
            remote.focus(spot)
            true
        }
        onClick {
            remote.press(spot)
            true
        }
    }
