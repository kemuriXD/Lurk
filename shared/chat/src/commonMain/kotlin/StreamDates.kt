package io.github.kemurixd.lurk.chat

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What the parsers give a message whose service sends no time with it, as Kick's rewards. */
internal val NO_TIME: Instant = Instant.fromEpochMilliseconds(0)

/**
 * Finds out by how much the dates of a stream are wrong, which about one in twenty is, by seconds or by minutes.
 *
 * It shows in the newest piece of the stream: when a playlist lists it for the first time, it is hardly older than its
 * way to here. Anything over or under that is the error, which stays the same for hours.
 *
 * `now` only counts what has passed. The service's own time comes from what it sends, never from the device's clock.
 */
internal class StreamDates {
    /** The service's time when `now` was zero. Whatever carries a time arrives late, so the latest is right. */
    private var serviceStart: Instant? = null
    private var newestEnd: Instant? = null
    private val ages = ArrayDeque<Duration>()

    /** What has to be added to the stream's dates. Zero while they are believable. */
    var correction: Duration = Duration.ZERO
        private set

    fun onServiceTime(
        time: Instant,
        now: Duration,
    ) {
        if (time == NO_TIME) return
        val start = time - now
        if (serviceStart.let { it == null || start > it }) serviceStart = start
    }

    /** The service's time; null until something has carried it. */
    fun serviceTime(now: Duration): Instant? = serviceStart?.plus(now)

    fun onListed(
        end: Instant,
        now: Duration,
    ) {
        val service = serviceTime(now) ?: return
        // An end that was seen before only gets older.
        if (newestEnd.let { it != null && end <= it }) return
        newestEnd = end
        ages += service - end
        if (ages.size > PIECES_KEPT) ages.removeFirst()
        // The youngest counts, so that one piece that comes late changes nothing.
        val error = ages.min() - USUAL_AGE
        // The first pieces may have been there for a while already, so at first only a large mistake counts.
        val tolerance = if (ages.size < PIECES_TO_KNOW) LARGE else SMALL
        if ((error - correction).absoluteValue >= tolerance) correction = error
    }

    private companion object {
        const val PIECES_KEPT = 5
        const val PIECES_TO_KNOW = 3

        /** From the end of a piece to the first playlist with it, on a healthy stream. */
        val USUAL_AGE = 600.milliseconds
        val LARGE = 3.seconds
        val SMALL = 500.milliseconds
    }
}
