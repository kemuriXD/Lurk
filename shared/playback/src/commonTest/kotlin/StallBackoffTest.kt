package io.github.kemurixd.lurk.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class StallBackoffTest {
    private val time = TestTimeSource()
    private val backoff = StallBackoff(time)

    @Test
    fun startsAtZero() {
        assertEquals(0, backoff.extraSegments())
    }

    @Test
    fun stallRaisesTargetBySegment() {
        backoff.onStall()
        assertEquals(1, backoff.extraSegments())
    }

    @Test
    fun stallsAccumulate() {
        repeat(3) { backoff.onStall() }
        assertEquals(3, backoff.extraSegments())
    }

    @Test
    fun steadyPeriodStepsBack() {
        backoff.onStall()
        backoff.onStall()
        time += 59.seconds
        assertEquals(2, backoff.extraSegments())
        time += 1.seconds
        assertEquals(1, backoff.extraSegments())
        time += 60.seconds
        assertEquals(0, backoff.extraSegments())
        time += 600.seconds
        assertEquals(0, backoff.extraSegments())
    }

    @Test
    fun longQuietSpellStepsBackOncePerWholePeriod() {
        repeat(3) { backoff.onStall() }
        time += 300.seconds
        assertEquals(0, backoff.extraSegments())
        repeat(3) { backoff.onStall() }
        time += 130.seconds
        assertEquals(1, backoff.extraSegments())
    }

    @Test
    fun stepsDoNotDriftWithPollCadence() {
        repeat(2) { backoff.onStall() }
        time += 61.seconds
        assertEquals(1, backoff.extraSegments())
        time += 59.seconds
        assertEquals(0, backoff.extraSegments())
    }

    @Test
    fun untilNextStepIsNullWithNothingToStepBack() {
        assertNull(backoff.untilNextStep())
    }

    @Test
    fun untilNextStepCountsDownTheSteadyPeriod() {
        backoff.onStall()
        assertEquals(60.seconds, backoff.untilNextStep())
        time += 45.seconds
        assertEquals(15.seconds, backoff.untilNextStep())
    }

    @Test
    fun untilNextStepRestartsAfterANewStall() {
        backoff.onStall()
        time += 45.seconds
        backoff.onStall()
        assertEquals(60.seconds, backoff.untilNextStep())
    }

    @Test
    fun untilNextStepIsNullOnceSteppedBackToZero() {
        backoff.onStall()
        time += 60.seconds
        assertNull(backoff.untilNextStep())
        assertEquals(0, backoff.extraSegments())
    }

    @Test
    fun stallDuringSteadyPeriodRestartsIt() {
        backoff.onStall()
        time += 40.seconds
        backoff.onStall()
        time += 40.seconds
        assertEquals(2, backoff.extraSegments())
        time += 20.seconds
        assertEquals(1, backoff.extraSegments())
    }

    @Test
    fun resetClears() {
        repeat(2) { backoff.onStall() }
        backoff.reset()
        assertEquals(0, backoff.extraSegments())
        backoff.onStall()
        assertEquals(1, backoff.extraSegments())
    }

    @Test
    fun steadyPeriodIsConfigurable() {
        val quick = StallBackoff(time, steadyPeriod = 10.seconds)
        quick.onStall()
        time += 10.seconds
        assertEquals(0, quick.extraSegments())
    }
}
