package io.github.kemurixd.lurk.android.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.requestFocus
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import io.github.kemurixd.lurk.android.common.ui.Press
import io.github.kemurixd.lurk.android.common.ui.pressed

/**
 * Marks something that can have the focus. The keys go to the whole frame and [TvModel] says where the focus is; this
 * tells the system, so that a screen reader follows along and can also move the focus and press.
 */
internal fun Modifier.tvSpot(
    spot: TvSpot,
    model: TvModel,
    chosen: Boolean? = null,
): Modifier =
    givingWay(spot, model).testTag(spot.tag).semantics(mergeDescendants = true) {
        focused = model.focused == spot
        requestFocus {
            model.focus(spot)
            true
        }
        if (!spot.isWaiting) {
            role = if (chosen == null) Role.Button else Role.Tab
            onClick {
                model.press(spot)
                true
            }
        }
        if (chosen != null) selected = chosen
    }

/** Shows that it is held down, in a layer of its own. */
private fun Modifier.givingWay(
    spot: TvSpot,
    model: TvModel,
): Modifier =
    when {
        spot.isWaiting -> this
        spot is TvSpot.Card || spot is TvSpot.InRow -> pressed(spot, Press.CARD) { model.pressed == spot }
        else -> pressed(spot, Press.BUTTON) { model.pressed == spot }
    }

/** Whether something is on its way here, so that there is nothing to press. */
private val TvSpot.isWaiting: Boolean
    get() = this == TvSpot.Loading || (this is TvSpot.InRow && card == null)

/** Whether [spot] has the focus, for what is composed differently then. Only a change of that composes it again. */
@Composable
internal fun TvModel.rememberFocused(spot: TvSpot): State<Boolean> =
    remember(this, spot) { derivedStateOf { focused == spot } }

internal val TvSpot.tag: String
    get() =
        when (this) {
            is TvSpot.Menu -> "menu ${place.name}"
            TvSpot.LiveChannels -> "live channels"
            is TvSpot.Filter -> "filter ${filter.name}"
            is TvSpot.Card -> "card $id"
            TvSpot.Watch -> "watch"
            is TvSpot.InRow -> "$row ${card ?: "loading"}"
            TvSpot.Loading -> "loading"
            TvSpot.TryAgain -> "try again"
            TvSpot.Answer -> "answer"
            TvSpot.BrowseLive -> "browse live"
        }

/** The arrows of the remote. */
internal val Moves =
    mapOf(
        Key.DirectionUp to TvMove.UP,
        Key.DirectionDown to TvMove.DOWN,
        Key.DirectionLeft to TvMove.LEFT,
        Key.DirectionRight to TvMove.RIGHT,
    )

/** Its middle button, and Enter on a keyboard. */
internal val Presses = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)

/** How far apart the moves of a held arrow are in Browse, at least. */
private const val HELD_MILLIS = 120L

/**
 * What the remote's keys do. A held arrow goes on moving; a press counts once, when the key comes up again.
 *
 * A held arrow repeats faster than a slow TV can build the rows of Browse, so some of the repeats are left out there. A
 * press of its own always counts. [now] is a clock in milliseconds.
 */
internal class TvKeys(
    private val model: TvModel,
    private val now: () -> Long,
) {
    private var movedAt = 0L

    fun on(event: KeyEvent): Boolean {
        val way = Moves[event.key]
        val down = event.type == KeyEventType.KeyDown
        when {
            way != null -> if (down) move(way, isHeld = event.nativeKeyEvent.repeatCount > 0)
            event.key !in Presses -> return false
            down -> if (event.nativeKeyEvent.repeatCount == 0) model.pressed = model.focused
            else -> release()
        }
        // The arrows are never left to the system, which would look for something to focus by itself.
        return true
    }

    private fun move(
        way: TvMove,
        isHeld: Boolean,
    ) {
        val time = now()
        if (isHeld && model.place == TvPlace.BROWSE && time - movedAt < HELD_MILLIS) return
        movedAt = time
        model.move(way)
    }

    private fun release() {
        val spot = model.pressed
        model.pressed = null
        if (spot == model.focused) model.press()
    }
}
