package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.runtime.BroadcastFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The first frames of a cold start take long, and the opening would lose its beginning to them. */
class OpeningStartTest {
    private val clock = BroadcastFrameClock()
    private val waiting: Job = CoroutineScope(clock + Dispatchers.Unconfined).launch { awaitSteadyFrames() }

    private fun frameAt(millis: Long) = clock.sendFrame(millis * 1_000_000)

    @Test
    fun itStartsWithTheSecondFrameWhenThatIsOnTime() {
        frameAt(0)
        assertFalse(waiting.isCompleted)

        frameAt(16)
        assertTrue(waiting.isCompleted)
    }

    @Test
    fun itWaitsForALateFrameToPass() {
        frameAt(0)
        frameAt(150)
        assertFalse(waiting.isCompleted)

        frameAt(166)
        assertTrue(waiting.isCompleted)
    }

    @Test
    fun aDeviceThatIsAlwaysLateGetsItsOpeningAllTheSame() {
        listOf(0L, 100L, 200L, 300L).forEach(::frameAt)
        assertFalse(waiting.isCompleted)

        frameAt(400)
        assertTrue(waiting.isCompleted)
    }
}
