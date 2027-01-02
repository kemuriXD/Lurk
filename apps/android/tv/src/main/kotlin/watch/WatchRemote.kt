package io.github.kemurixd.lurk.android.tv.watch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import io.github.kemurixd.lurk.android.tv.Moves
import io.github.kemurixd.lurk.android.tv.Presses
import io.github.kemurixd.lurk.android.tv.TvMove
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView

/** Whether the view has the controls of a picture, rather than a message. Only then do the state's controls count. */
internal val WatchView.hasControls: Boolean get() = this == WatchView.PLAYING || this == WatchView.PAUSED

/** Whether the stream plays no more, and others are offered in its place. */
internal val WatchView.isOver: Boolean get() = this == WatchView.WONT_PLAY || this == WatchView.ENDED

/**
 * What the remote does while a stream is open: where the focus is in each view, and what a press of a key asks for.
 *
 * The focus follows from [state] and from where the viewer has been, so it is never on something that isn't there.
 * It has one function for each thing the remote or a screen reader can do, hence the suppression.
 */
@Suppress("TooManyFunctions")
internal class WatchRemote(
    state: WatchUiState,
    private val chat: ChatRemote,
    private val onChat: () -> Unit = {},
    private val onIntent: (WatchIntent) -> Unit,
) {
    var state by mutableStateOf(state)
        private set

    /** The button that was used last. */
    private var lastButton by mutableStateOf<WatchSpot>(WatchSpot.PlayPause)

    /** The notice in chat the viewer went up to from the buttons. */
    private var lastNotice by mutableStateOf<String?>(null)

    /** The tile the viewer has been on since the tiles came up, or null for the first. */
    private var lastTile by mutableStateOf<String?>(null)

    /** The focus is below the message of a stream that won't play. */
    private var isBelow by mutableStateOf(false)

    /** The key that brought the controls up. It does nothing else until it is pressed anew. */
    private var waking: Key? = null

    /** What had the focus when the key went down. A press that ends somewhere else, or began in the lists, is none. */
    var pressed by mutableStateOf<WatchSpot?>(null)
        private set

    /** The controls of a picture can be seen. */
    val hasControls: Boolean get() = state.view.hasControls && state.controls && !state.switching

    private val areHidden: Boolean get() = state.view == WatchView.PLAYING && !state.controls && !state.switching

    private val buttons: List<WatchSpot>
        get() =
            listOfNotNull(
                WatchSpot.PlayPause,
                WatchSpot.BackToLive.takeIf { state.backToLive },
                WatchSpot.Chat,
                WatchSpot.Switch,
            )

    /** The button with the focus, also while the controls fade away and nothing on them has it any more. */
    val button: WatchSpot get() = lastButton.takeIf { it in buttons } ?: WatchSpot.PlayPause

    /** Whether [spot] is the white one of the buttons, also while they fade away. */
    fun isLit(spot: WatchSpot): Boolean = notice == null && button == spot

    /** Whether [spot] is where the viewer is. While the settings of chat are open they have the keys. */
    fun hasFocus(spot: WatchSpot): Boolean = chat.page == null && focused == spot

    private val tiles: List<WatchSpot.Tile> get() = state.switchTo.map { WatchSpot.Tile(it.key) }

    private val tile: WatchSpot? get() = tiles.firstOrNull { it.id == lastTile } ?: tiles.firstOrNull()

    val focused: WatchSpot
        get() =
            when (state.view) {
                WatchView.STARTING -> WatchSpot.Picture

                WatchView.RECONNECTING -> WatchSpot.Answer

                WatchView.WONT_PLAY -> tile.takeIf { isBelow } ?: WatchSpot.Answer

                // The button of this message isn't ready.
                WatchView.ENDED -> tile ?: WatchSpot.Picture

                WatchView.PLAYING, WatchView.PAUSED -> onPicture
            }

    private val onPicture: WatchSpot
        get() =
            when {
                state.switching -> tile ?: WatchSpot.Picture
                state.controls -> notice ?: button
                else -> WatchSpot.Picture
            }

    private val notice: WatchSpot.Notice?
        get() = lastNotice?.takeIf { chat.isShown && it in chat.notices }?.let(WatchSpot::Notice)

    val isOnNotice: Boolean get() = hasControls && notice != null

    /** Takes in what the stream has become. */
    fun show(next: WatchUiState) {
        val before = state
        state = next
        // One that has gone is forgotten, or the focus would jump to it when it is back.
        lastButton = button
        if (!before.controls) lastNotice = null
        if (before.view.isOver != next.view.isOver || before.switching != next.switching) {
            lastTile = null
            isBelow = false
        }
    }

    /** Gives the focus to [spot] if it is there to have it. */
    fun focus(spot: WatchSpot) {
        when (spot) {
            is WatchSpot.Tile -> {
                if (spot !in tiles) return
                lastTile = spot.id
                isBelow = true
            }

            WatchSpot.Answer -> {
                isBelow = false
            }

            is WatchSpot.Notice -> {
                if (hasControls) lastNotice = spot.id
            }

            else -> {
                if (!hasControls || spot !in buttons) return
                lastButton = spot
                lastNotice = null
            }
        }
    }

    fun move(way: TvMove) {
        val row = if (focused is WatchSpot.Tile) tiles else buttons.takeIf { hasControls }.orEmpty()
        val at = row.indexOf(focused)
        when (way) {
            TvMove.LEFT -> row.getOrNull(at - 1)?.takeIf { at > 0 }?.let(::focus)
            TvMove.RIGHT -> row.getOrNull(at + 1)?.takeIf { at >= 0 }?.let(::focus)
            TvMove.UP -> if (state.view == WatchView.WONT_PLAY) focus(WatchSpot.Answer) else toNotice(-1)
            TvMove.DOWN -> if (state.view == WatchView.WONT_PLAY) tile?.let(::focus) else toNotice(1)
        }
    }

    /** The notices stand above the buttons, the last one closest to them. */
    private fun toNotice(by: Int) {
        if (!hasControls || !chat.isShown) return
        val all = chat.notices
        val at = notice?.let { all.indexOf(it.id) } ?: all.size
        if (at + by >= 0) focus(all.getOrNull(at + by)?.let(WatchSpot::Notice) ?: button)
    }

    fun press(spot: WatchSpot = focused) {
        // A screen reader can press what doesn't have the focus.
        if (spot != focused) focus(spot)
        if (spot != focused) return
        when (spot) {
            WatchSpot.Picture -> stay()
            WatchSpot.PlayPause -> onIntent(WatchIntent.PlayPause)
            WatchSpot.BackToLive -> onIntent(WatchIntent.BackToLive)
            WatchSpot.Chat -> onChat()
            WatchSpot.Switch -> onIntent(WatchIntent.ShowSwitch(true))
            WatchSpot.Answer -> onIntent(answer())
            is WatchSpot.Notice -> chat.dismiss(spot.id)
            is WatchSpot.Tile -> state.switchTo.find { it.key == spot.id }?.let { onIntent(WatchIntent.SwitchTo(it)) }
        }
    }

    private fun answer(): WatchIntent =
        if (state.view == WatchView.WONT_PLAY) WatchIntent.TryAgain else WatchIntent.Reload

    /** Closes the tiles or takes the controls away, and returns false when there is nothing left but to leave. */
    fun goBack(): Boolean {
        when {
            state.switching -> onIntent(WatchIntent.ShowSwitch(false))
            state.view == WatchView.PLAYING && state.controls -> onIntent(WatchIntent.Tap)
            else -> return false
        }
        return true
    }

    /** Shows the controls, or keeps them longer. In front of a message they would only come up after it. */
    private fun stay() {
        if (state.view.hasControls) onIntent(WatchIntent.Press)
    }

    /**
     * What the keys do. A held arrow goes on moving; a press counts once, when the key comes up again. Keys that only
     * play or only pause are left to the system, which gives them to the player.
     */
    fun on(event: KeyEvent): Boolean {
        val isDown = event.type == KeyEventType.KeyDown
        val isFirst = isDown && event.nativeKeyEvent.repeatCount == 0
        when (event.key) {
            Key.MediaPlayPause -> if (isFirst && !state.view.isOver) onIntent(WatchIntent.PlayPause)
            in Presses, in Moves -> steer(event.key, isDown, isFirst)
            else -> return false
        }
        // The arrows are never left to the system, which would look for something to focus by itself.
        return true
    }

    private fun steer(
        key: Key,
        isDown: Boolean,
        isFirst: Boolean,
    ) {
        if (isFirst) waking = key.takeIf { areHidden }
        val way = Moves[key]
        when {
            key == waking -> if (isFirst) stay()
            isDown && way != null -> move(way).also { stay() }
            isFirst -> pressed = focused.also { stay() }
            isDown -> hold()
            !isDown && way == null -> release()
        }
    }

    /** Held down, the chat button opens what there is to set about it. */
    private fun hold() {
        if (pressed != WatchSpot.Chat || !chat.isShown) return
        pressed = null
        chat.open()
    }

    private fun release() {
        val spot = pressed
        pressed = null
        // Where there is nothing to press, the key has already done what it can.
        if (spot == focused && spot != WatchSpot.Picture) press()
    }
}
