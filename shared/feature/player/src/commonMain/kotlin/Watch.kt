package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.common.sortedByViewers

/** What the watching screen shows. It holds no playlist address: a [Stream] only has the service's public pictures. */
data class WatchUiState(
    /** The channel on screen with its latest title and viewers; null while nothing is open. */
    val stream: Stream? = null,
    val view: WatchView = WatchView.STARTING,
    /** The picture is waiting for more of the stream. Only in [WatchView.PLAYING]. */
    val buffering: Boolean = false,
    /**
     * Whether the controls are up. They hide by themselves only in [WatchView.PLAYING] with the switch list closed,
     * and are always up otherwise. A view that draws no controls (TV shows only a message and its button in every view
     * but playing and paused) goes by [view] instead.
     */
    val controls: Boolean = true,
    /** The dot by the running time is red. It is grey while paused and while [backToLive] is offered. */
    val live: Boolean = false,
    /** It plays, but has fallen too far behind by itself. Not while paused: Play goes to live anyway. */
    val backToLive: Boolean = false,
    /** The viewer has the switch list open. Never once it is over: those views show the list anyway. */
    val switching: Boolean = false,
    /**
     * Up to four other channels, while [switching] and in [WatchView.WONT_PLAY] and [WatchView.ENDED]; may be empty.
     * While they are shown each keeps its place and only its details change.
     */
    val switchTo: List<Stream> = emptyList(),
)

enum class WatchView {
    /** Nothing has been on screen yet, or the viewer asked for a reload. */
    STARTING,
    PLAYING,

    /**
     * Paused by the viewer or the system. It comes before everything but the end: a paused stream that is still
     * starting or reconnecting shows this too, and plays only when the viewer says so. The button is "Play" here and
     * "Pause" in every other view that has one.
     */
    PAUSED,
    RECONNECTING,
    WONT_PLAY,

    /** Over, or it was not live to begin with. */
    ENDED,
}

sealed class WatchIntent {
    data class Open(
        val stream: Stream,
    ) : WatchIntent()

    /** Leaves the stream: it stops. */
    data object Close : WatchIntent()

    /**
     * Shows or hides the controls. Does nothing while they are up by themselves (see [WatchUiState.controls]), so a
     * Back button that hides them first has to leave in those views.
     */
    data object Tap : WatchIntent()

    /** A remote's button: shows the controls, and keeps them longer when they are up. */
    data object Press : WatchIntent()

    data object PlayPause : WatchIntent()

    data object BackToLive : WatchIntent()

    data object Reload : WatchIntent()

    data object TryAgain : WatchIntent()

    data class ShowSwitch(
        val on: Boolean,
    ) : WatchIntent()

    data class SwitchTo(
        val stream: Stream,
    ) : WatchIntent()

    /** The app is not on screen any more. Not for a turned phone or a dialog over the app. */
    data object AppLeft : WatchIntent()

    /**
     * The device goes to sleep, so nothing plays by itself when the app returns. It means [AppLeft] too, and counts
     * just as much when the app has left already.
     */
    data object DeviceSleeps : WatchIntent()

    /** The app is back on screen. Means nothing without an [AppLeft] or [DeviceSleeps] before it. */
    data object AppReturned : WatchIntent()
}

/** How many channels the switch list offers. */
private const val OFFERED = 4

internal val WatchView.isOver: Boolean get() = this == WatchView.WONT_PLAY || this == WatchView.ENDED

internal fun NowPlayingState.watchView(): WatchView =
    when (phase) {
        is Phase.Failed -> {
            WatchView.WONT_PLAY
        }

        Phase.Ended, Phase.Offline -> {
            WatchView.ENDED
        }

        else -> {
            when {
                paused -> WatchView.PAUSED

                phase == Phase.Reconnecting -> WatchView.RECONNECTING

                // A pause that was just lifted still says Paused.
                started -> WatchView.PLAYING

                else -> WatchView.STARTING
            }
        }
    }

/** This stream as it was opened, with what [live] knows better by now. */
internal fun Stream.updatedFrom(live: Stream): Stream =
    copy(
        displayName = displayName.ifBlank { live.displayName },
        title = live.title,
        category = live.category ?: category,
        viewers = live.viewers,
        startedAt = live.startedAt ?: startedAt,
        avatarUrl = avatarUrl ?: live.avatarUrl,
    )

/**
 * The channels to offer beside the one called [current]: these, each in its place with its [latest] details, then the
 * biggest others while there is room. One that has gone keeps its place too, so that nothing moves under a finger.
 */
internal fun List<Stream>.offerFrom(
    latest: List<Stream>,
    current: String,
): List<Stream> {
    val others = latest.sortedByViewers().distinctBy { it.key }.filter { it.key != current }
    val byKey = others.associateBy { it.key }
    val kept = map { byKey[it.key] ?: it }
    val places = kept.map { it.key }.toSet()
    return kept + others.filter { it.key !in places }.take(OFFERED - kept.size)
}
