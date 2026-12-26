package io.github.kemurixd.lurk.playback

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Moves the live target back after rebuffers: each stall adds one segment, and each whole [steadyPeriod]
 * without a stall takes one away again, down to zero. A stall restarts the period. Step-downs are counted
 * in whole periods from the last stall, so the result does not depend on how often it is read.
 *
 * The caller should `delay(untilNextStep())` while it is non-null, then read [extraSegments] and re-apply
 * [liveTarget].
 *
 * Not thread-safe: call it from one coroutine context.
 */
class StallBackoff(
    private val timeSource: TimeSource,
    private val steadyPeriod: Duration = 60.seconds,
) {
    private var extra = 0
    private var since: TimeMark = timeSource.markNow()

    fun onStall() {
        extra++
        since = timeSource.markNow()
    }

    /** Segments to add to the live target. Advances state: applies every whole steady period that has passed. */
    fun extraSegments(): Int {
        catchUp()
        return extra
    }

    /** Time until the next step-down, or null when there is nothing to step back. */
    fun untilNextStep(): Duration? {
        catchUp()
        return if (extra == 0) null else steadyPeriod - since.elapsedNow()
    }

    fun reset() {
        extra = 0
        since = timeSource.markNow()
    }

    private fun catchUp() {
        if (extra == 0) return
        val periods = (since.elapsedNow() / steadyPeriod).toLong()
        if (periods <= 0) return
        val steps = minOf(extra.toLong(), periods).toInt()
        extra -= steps
        since += steadyPeriod * steps
    }
}
