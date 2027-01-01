package io.github.kemurixd.lurk.android.tv.watch

import io.github.kemurixd.lurk.android.tv.NOW
import io.github.kemurixd.lurk.android.tv.channel
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import io.github.kemurixd.lurk.feature.testing.testStream
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A made-up channel that has been live for the time in the drawings. */
internal fun watched(platform: Platform = Platform.TWITCH): Stream =
    testStream(
        platform,
        login = "mossback",
        displayName = "Mossback",
        viewers = 4_200,
        title = "Winter giveaway stream! !tactics !giveaway",
    ).copy(
        startedAt = NOW - (3.hours + 46.minutes + 12.seconds),
        avatarUrl = "https://pictures.invalid/1.jpg",
        thumbnailUrl = "https://pictures.invalid/2.jpg",
    )

/** The channels to switch to. */
internal val Others: List<Stream> = List(4) { channel(it + 1) }

/** What the core says in [view]. */
internal fun watching(
    view: WatchView = WatchView.PLAYING,
    controls: Boolean = true,
    stream: Stream = watched(),
    switching: Boolean = false,
    others: List<Stream> = Others,
    behind: Boolean = false,
): WatchUiState {
    val over = view == WatchView.WONT_PLAY || view == WatchView.ENDED
    return WatchUiState(
        stream = stream,
        view = view,
        controls = controls,
        live = !over && !behind && view != WatchView.PAUSED,
        backToLive = behind,
        switching = switching,
        switchTo = if (over || switching) others else emptyList(),
    )
}
