package io.github.kemurixd.lurk.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kemurixd.lurk.core.common.DeviceTime
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.getOrNull
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.endingWith
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The watching screen: what [nowPlaying] is doing, in the few views the screen has, with its controls, the channel's
 * latest details and other channels to switch to.
 *
 * - Only [nowPlaying] says whether a stream is over. The details, asked for at once and then each minute while [state]
 *   has a collector, never do: an answer that fails or says "not live" changes nothing.
 * - The controls hide [controlsStay] after the last press, counted from the moment there is a picture. It is asked each
 *   time, because a screen reader that is switched on meanwhile needs them for longer.
 * - [others] is collected only while the channels to switch to are shown.
 * - Leaving the app pauses the stream, and until the app is back nothing plays: a stream opened meanwhile waits, and
 *   the other playback commands are dropped. Coming back goes to live. What played or was opened plays on by itself
 *   after at most [SHORT_AWAY] with the device awake; after a longer time or a sleep it stays paused. What the viewer
 *   did last from outside the app, such as in the notification, wins over that. What was over, or ended meanwhile,
 *   stays as it is.
 * - Sound without a watching screen doesn't exist yet, so clearing this view model stops the stream just as
 *   [WatchIntent.Close] does. Keep one for the whole app window: clearing an old one would stop the stream that a newer
 *   one has opened.
 *
 * [state] holds the latest content whether or not anyone collects it, so a screen that comes back shows it at once.
 * Collecting it ends when the view model is cleared. Call [onIntent] from the main thread.
 */
@Suppress("TooManyFunctions", "LongParameterList")
class WatchViewModel(
    private val nowPlaying: NowPlaying,
    private val platforms: List<StreamingPlatform>,
    private val others: Flow<List<Stream>>,
    private val controlsStay: () -> Duration,
    private val dispatchers: DispatcherProvider,
    // Has to go on while the device sleeps, or a night away would look short.
    private val timeSource: TimeSource.WithComparableMarks = DeviceTime,
) : ViewModel() {
    private val shown = MutableStateFlow(WatchUiState())
    val state: StateFlow<WatchUiState> = shown.asStateFlow().endingWith(viewModelScope)

    /** The view by now, which [state] may show only in a moment. */
    private val view: WatchView get() = nowPlaying.state.value.watchView()

    // Everything below is read and written on the main thread only.

    /** Whether the controls are up while they may hide, and the wait that hides them. */
    private var controls = true
    private var hiding: Job? = null
    private var switching = false

    /** When the app left, or null while it is on screen, and whether the device has gone to sleep since. */
    private var leftAt: TimeMark? = null
    private var slept = false
    private val away: Boolean get() = leftAt != null

    /** The stream plays again when the app returns, if that is soon. */
    private var playOnReturn = false

    /** The stream has been paused since the app left. If it plays after that, the viewer did it from outside. */
    private var pausedAway = false

    /** The stream as it was opened, the same with its latest details, and when those were asked for. */
    private var opened: Stream? = null
    private var detailed: Stream? = null
    private var askedAt: TimeMark? = null

    private var offered: List<Stream> = emptyList()

    /** The stream whose details are kept fresh, and the channel that others are offered beside. Null for none. */
    private val refreshing = MutableStateFlow<Stream?>(null)
    private val offeringBeside = MutableStateFlow<String?>(null)

    init {
        show()
        launchOnMain {
            merge(nowPlaying.state, nowPlaying.behindLive).collect {
                noticeOutside()
                show()
            }
        }
        launchOnMain {
            combine(refreshing, shown.subscriptionCount) { stream, collectors -> stream.takeIf { collectors > 0 } }
                .distinctUntilChanged()
                .collectLatest { if (it != null) keepDetailsFresh(it) }
        }
        launchOnMain {
            offeringBeside.collectLatest { channel ->
                if (channel == null) return@collectLatest
                others.collect {
                    // The list may have been closed since this was sent.
                    if (offeringBeside.value != channel) return@collect
                    offered = offered.offerFrom(it, channel)
                    show()
                }
            }
        }
    }

    /** Handles a user action. */
    fun onIntent(intent: WatchIntent) {
        when (intent) {
            is WatchIntent.Open -> open(intent.stream)
            is WatchIntent.SwitchTo -> open(intent.stream)
            WatchIntent.Close -> close()
            WatchIntent.Tap -> tap()
            WatchIntent.Press -> press()
            is WatchIntent.ShowSwitch -> showSwitch(intent.on)
            WatchIntent.AppLeft -> leave()
            WatchIntent.DeviceSleeps -> sleep()
            WatchIntent.AppReturned -> comeBack()
            else -> onPlaybackIntent(intent)
        }
    }

    private fun onPlaybackIntent(intent: WatchIntent) {
        if (away) return
        when (intent) {
            WatchIntent.PlayPause -> nowPlaying.playPause()

            // For a stream that is over this would start it again.
            WatchIntent.BackToLive -> if (!view.isOver) nowPlaying.resync(play = true)

            WatchIntent.Reload, WatchIntent.TryAgain -> nowPlaying.reload()

            else -> return
        }
        press()
    }

    private fun open(stream: Stream) {
        if (away) {
            playOnReturn = true
            pausedAway = false
        }
        nowPlaying.open(stream, play = !away)
        switching = false
        press()
    }

    private fun close() {
        nowPlaying.stop()
        playOnReturn = false
        switching = false
        press()
    }

    private fun leave() {
        if (away) return
        leftAt = timeSource.markNow()
        pausedAway = false
        show()
        afterEarlierCommands {
            val now = nowPlaying.state.value
            val plays = now.stream != null && !now.paused && !view.isOver
            if (plays) playOnReturn = true
            nowPlaying.pause()
        }
    }

    private fun sleep() {
        slept = true
        leave()
    }

    private fun comeBack() {
        val left = leftAt ?: return
        val soon = !slept && left.elapsedNow() <= SHORT_AWAY
        leftAt = null
        slept = false
        show()
        afterEarlierCommands {
            if (!soon) playOnReturn = false
            // Gone again already: the next return decides.
            if (away) return@afterEarlierCommands
            val play = playOnReturn
            playOnReturn = false
            if (!view.isOver) nowPlaying.resync(play)
        }
    }

    /** Notes when the viewer has taken over from outside the app, where the controls go straight to the engine. */
    private fun noticeOutside() {
        if (!away) return
        if (nowPlaying.state.value.paused) {
            pausedAway = true
        } else if (pausedAway) {
            playOnReturn = false
        }
    }

    /**
     * [NowPlaying] runs its commands in order on the main dispatcher, and its state shows them only then. This waits
     * for those already given, such as an open in the same moment as leaving.
     */
    private fun afterEarlierCommands(block: () -> Unit) = launchOnMain { block() }

    private fun launchOnMain(block: suspend () -> Unit): Job = viewModelScope.launch(dispatchers.main) { block() }

    private fun tap() {
        if (!canHideControls()) return
        if (controls) {
            stopHiding()
            controls = false
            show()
        } else {
            press()
        }
    }

    /** Shows the controls and counts their time from now. */
    private fun press() {
        stopHiding()
        controls = true
        show()
    }

    private fun showSwitch(on: Boolean) {
        switching = on
        press()
    }

    private fun canHideControls(): Boolean = view == WatchView.PLAYING && !switching

    private fun stopHiding() {
        hiding?.cancel()
        hiding = null
    }

    /** Brings the state, and all that depends on it, in line with everything above and with [nowPlaying]. */
    private fun show() {
        val now = nowPlaying.state.value
        val view = view
        // The list is part of those pages, so there is nothing left to close.
        if (view.isOver || now.stream == null) switching = false
        timeControls()
        if (opened != now.stream) {
            opened = now.stream
            detailed = now.stream
            askedAt = null
        }
        val beside = now.stream?.key?.takeIf { switching || view.isOver }
        if (beside != offeringBeside.value) offered = emptyList()

        val behind = view == WatchView.PAUSED || (view == WatchView.PLAYING && nowPlaying.behindLive.value)
        shown.value =
            WatchUiState(
                stream = detailed,
                view = view,
                buffering = view == WatchView.PLAYING && now.phase == Phase.Buffering,
                controls = controls || !canHideControls(),
                live = now.stream != null && !view.isOver && !behind,
                backToLive = behind,
                switching = switching,
                switchTo = offered,
            )
        offeringBeside.value = beside
        refreshing.value = now.stream.takeIf { !view.isOver && !away }
    }

    private fun timeControls() {
        // After a pause or a closed list they stay a while longer; a reconnect brings nothing up by itself.
        if (view == WatchView.PAUSED || switching) controls = true
        if (!canHideControls()) {
            stopHiding()
        } else if (controls && hiding == null) {
            hiding =
                launchOnMain {
                    delay(controlsStay())
                    hiding = null
                    controls = false
                    show()
                }
        }
    }

    /** Never returns. An answer that is dropped because nobody looks any more doesn't count as asked. */
    private suspend fun keepDetailsFresh(stream: Stream) {
        while (true) {
            askedAt?.let { delay(REFRESH_EVERY - it.elapsedNow()) }
            val now = timeSource.markNow()
            val live = withContext(dispatchers.io) { platforms.ask(stream.channel) }.getOrNull()?.live
            // Another stream may have been opened since, and this is only told in a moment.
            if (opened != stream) return
            askedAt = now
            if (live != null) {
                detailed = stream.updatedFrom(live)
                show()
            }
        }
    }

    override fun onCleared() = nowPlaying.stop()

    private companion object {
        val REFRESH_EVERY = 1.minutes

        /** A look at another app. After a longer time away nobody expects sound from a return. */
        val SHORT_AWAY = 30.seconds
    }
}
