package io.github.kemurixd.lurk.chat

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.AbstractLongTimeSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

@OptIn(ExperimentalCoroutinesApi::class)
class HeartbeatTest {
    private class Watch(
        private val test: TestScope,
        quietFor: Duration,
        ask: (suspend () -> Unit)? = null,
        time: kotlin.time.TimeSource.WithComparableMarks = test.testTimeSource,
    ) {
        val frames = Channel<String>(Channel.UNLIMITED)
        val seen = mutableListOf<String>()
        var released = false
        var over = false
        var failure: Throwable? = null

        init {
            test.backgroundScope.launch {
                try {
                    Heartbeat(quietFor, answerWithin = 10.seconds, time = time)
                        .watch(frames.consumeAsFlow().onCompletion { released = true }, ask)
                        .collect { seen += it }
                } catch (e: IllegalStateException) {
                    failure = e
                }
                over = true
            }
            test.runCurrent()
        }

        fun send(frame: String) {
            frames.trySend(frame)
            test.runCurrent()
        }

        fun wait(duration: Duration) {
            test.advanceTimeBy(duration)
            test.runCurrent()
        }
    }

    @Test
    fun silenceEndsTheConnection() =
        runTest {
            val watch = Watch(this, quietFor = 35.seconds)
            watch.wait(20.seconds)
            watch.send("a")
            watch.wait(34.seconds + 999.milliseconds)
            assertFalse(watch.over)
            watch.wait(1.milliseconds)
            assertTrue(watch.over)
            assertTrue(watch.released)
            assertEquals(listOf("a"), watch.seen)
        }

    @Test
    fun aConnectionThatNeverSaysAnythingEndsToo() =
        runTest {
            val watch = Watch(this, quietFor = 35.seconds)
            watch.wait(35.seconds)
            assertTrue(watch.over)
        }

    @Test
    fun framesKeepItGoing() =
        runTest {
            val watch = Watch(this, quietFor = 35.seconds)
            repeat(100) {
                watch.wait(25.seconds)
                watch.send("$it")
            }
            assertFalse(watch.over)
            assertEquals(100, watch.seen.size)
        }

    @Test
    fun asksBeforeItGivesUp() =
        runTest {
            var asked = 0
            val watch = Watch(this, quietFor = 30.seconds, ask = { asked++ })
            watch.wait(29.seconds)
            assertEquals(0, asked)
            watch.wait(1.seconds)
            assertEquals(1, asked)
            watch.wait(9.seconds)
            assertFalse(watch.over)
            watch.wait(1.seconds)
            assertTrue(watch.over)
            assertEquals(1, asked)
        }

    @Test
    fun anAnswerStartsItAllOver() =
        runTest {
            var asked = 0
            val watch = Watch(this, quietFor = 30.seconds, ask = { asked++ })
            watch.wait(39.seconds)
            watch.send("answer")
            watch.wait(29.seconds)
            assertEquals(1, asked)
            watch.wait(1.seconds)
            assertEquals(2, asked)
            assertFalse(watch.over)
        }

    @Test
    fun aQuestionThatCannotBeSentIsNoAnswer() =
        runTest {
            val watch = Watch(this, quietFor = 30.seconds, ask = { awaitCancellation() })
            watch.wait(40.seconds)
            assertTrue(watch.over)
        }

    /** While a device sleeps, waiting stands still but the other end doesn't. */
    @Test
    fun timeAsleepCounts() =
        runTest {
            var slept = Duration.ZERO
            val awake = testTimeSource
            val begin = awake.markNow()
            val time =
                object : AbstractLongTimeSource(DurationUnit.MILLISECONDS) {
                    override fun read() = (begin.elapsedNow() + slept).inWholeMilliseconds
                }
            val watch = Watch(this, quietFor = 35.seconds, time = time)
            watch.send("a")
            watch.wait(3.seconds)
            slept = 10.minutes
            watch.wait(5.seconds)
            assertTrue(watch.over)
        }

    @Test
    fun theEndAndTheErrorOfTheConnectionGoOn() =
        runTest {
            val closed = Watch(this, quietFor = 35.seconds)
            closed.send("a")
            closed.frames.close()
            runCurrent()
            assertTrue(closed.over)
            assertEquals(null, closed.failure)

            val failed = Watch(this, quietFor = 35.seconds)
            failed.send("a")
            failed.frames.close(IllegalStateException("gone"))
            runCurrent()
            assertEquals(listOf("a"), failed.seen)
            assertIs<IllegalStateException>(failed.failure)
        }
}
