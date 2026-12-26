package io.github.kemurixd.lurk.apple

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val TURN_SECONDS = 0.01

class AppleNetworkStatusTest {
    private val monitor = FakePathMonitor()
    private val status = AppleNetworkStatus(monitor)

    @Test
    fun isOnlineUntilTheFirstAnswer() {
        assertTrue(status.isOnline.value)
        assertFalse(status.isMetered.value)
    }

    @Test
    fun followsTheMonitor() {
        monitor.answer(false, false)
        assertFalse(status.isOnline.value)

        monitor.answer(true, true)
        assertTrue(status.isOnline.value)
        assertTrue(status.isMetered.value)
    }

    @Test
    fun knowsWhatTheNetworkCostsOnceItIsBack() {
        monitor.answer(false, false)
        val seen = mutableListOf<Boolean>()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        scope.launch { status.isOnline.collect { if (it) seen += status.isMetered.value } }

        monitor.answer(true, true)

        assertEquals(listOf(true), seen)
        scope.cancel()
    }

    @Test
    fun anAnswerAfterCloseChangesNothing() {
        status.close()
        status.close()
        monitor.answer(false, true)

        assertEquals(1, monitor.cancels)
        assertTrue(status.isOnline.value)
        assertFalse(status.isMetered.value)
    }

    /** What it says depends on the machine, but it has to say something, and on the main thread. */
    @Test
    fun theSystemAnswers() {
        val system = SystemPathMonitor()
        var answers = 0
        system.start { _, _ -> answers++ }

        val started = TimeSource.Monotonic.markNow()
        while (answers == 0 && started.elapsedNow() < 10.seconds) {
            NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(TURN_SECONDS))
        }

        assertTrue(answers > 0)
        system.cancel()
    }
}
