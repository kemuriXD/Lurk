package io.github.kemurixd.lurk.android.phone.watch

import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import io.github.kemurixd.lurk.feature.testing.testStream
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

internal val NOW: Instant = Instant.parse("2026-12-20T21:41:00Z")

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

/** What the core says in [view]. */
internal fun watching(
    view: WatchView,
    controls: Boolean = true,
    platform: Platform = Platform.TWITCH,
    buffering: Boolean = false,
    behind: Boolean = false,
): WatchUiState {
    val over = view == WatchView.WONT_PLAY || view == WatchView.ENDED
    return WatchUiState(
        stream = watched(platform),
        view = view,
        buffering = buffering,
        controls = controls,
        live = !over && !behind && view != WatchView.PAUSED,
        backToLive = behind,
    )
}
