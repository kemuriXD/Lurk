package io.github.kemurixd.lurk.chat

import kotlin.time.Instant

/** What the chat hears about the picture beside it. All times are the service's, by the dates of the stream. */
sealed interface PictureReport {
    /** What is on screen. [date] is null while the stream doesn't say, and the last one known while nothing moves. */
    class Shown(
        val date: Instant?,
        val motion: Motion,
    ) : PictureReport

    /** A playlist has come whose newest piece ends at [end]. Not for one with ads, which are listed far ahead. */
    class Listed(
        val end: Instant,
        val serverTime: Instant?,
    ) : PictureReport

    /** There is no picture, and none is on its way. */
    data object Gone : PictureReport
}

enum class Motion {
    MOVING,

    /** It stands still because it has to load. */
    LOADING,

    /** By the viewer or the system. Until it is back, chat goes on without it. */
    PAUSED,
}
