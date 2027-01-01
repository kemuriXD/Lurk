package io.github.kemurixd.lurk.chat

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** A [ChatSession] beside a picture. Message `m-<n>` is sent at second n, and the picture is 8 s behind. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatSessionPictureTest {
    private val picture = MutableSharedFlow<PictureReport>(extraBufferCapacity = 16)

    private fun at(second: Double) = Instant.fromEpochMilliseconds(TS_BASE_MS) + second.seconds

    /** What the player and a healthy stream say at [second]. */
    private fun TestScope.plays(
        second: Int,
        motion: Motion = Motion.MOVING,
    ) {
        if (second * 1000L > currentTime) advanceTimeBy(second * 1000L - currentTime)
        runCurrent()
        picture.tryEmit(PictureReport.Listed(at(second - 0.6), at(second.toDouble())))
        picture.tryEmit(PictureReport.Shown(at(second - 8.0), motion))
        runCurrent()
    }

    @Test
    fun messagesComeOutWithThePicture() =
        runTest {
            val rig = Rig(this, picture = picture).start()
            plays(0)
            rig.transport.last.send(privmsg(0))
            plays(1)
            rig.transport.last.send(privmsg(1))
            (2..8).forEach { plays(it) }
            advanceTimeBy(250.milliseconds)
            runCurrent()
            assertEquals(listOf("m-0"), rig.ids)
            val before = rig.emissions.size
            advanceTimeBy(500.milliseconds)
            runCurrent()
            assertEquals(before, rig.emissions.size, "looking alone changes nothing")
            plays(9)
            advanceTimeBy(250.milliseconds)
            runCurrent()
            assertEquals(listOf("m-0", "m-1"), rig.ids)
            assertEquals(before + 1, rig.emissions.size)
        }

    @Test
    fun aMessageDeletedWhileItWaitsNeverShows() =
        runTest {
            val rig = Rig(this, picture = picture).start()
            plays(0)
            rig.transport.last.send(privmsg(0))
            plays(1)
            rig.transport.last.send(privmsg(1))
            plays(2)
            rig.transport.last.send(clearMsg("m-0"))
            (3..12).forEach { plays(it) }
            assertEquals(listOf("m-1"), rig.ids)
            assertTrue(rig.emissions.none { state -> state.items.any { it.message.id == "m-0" } })
        }

    @Test
    fun aDropWhileMessagesWaitLosesNothingAndShowsNothingTwice() =
        runTest {
            val history =
                FakeHistory(
                    { recentMessages() },
                    { recentMessages(privmsg(0), privmsg(1), privmsg(2), privmsg(3)) },
                )
            val rig = Rig(this, history = history, picture = picture).start()
            plays(0)
            rig.transport.last.send(privmsg(0))
            plays(1)
            rig.transport.last.send(privmsg(1))
            plays(2)
            rig.transport.last.drop()
            runCurrent()
            assertEquals(listOf("system:reconnecting:1"), rig.ids, "the line doesn't wait for the picture")
            plays(5)
            assertEquals(2, rig.transport.connections.size)
            rig.transport.last.send(privmsg(3), privmsg(5))
            (6..14).forEach { plays(it) }
            assertEquals(2, history.calls)
            assertEquals(listOf("system:reconnecting:1", "m-0", "m-1", "m-2", "m-3", "m-5"), rig.ids)
        }

    @Test
    fun historyFromBeforeThePictureIsThereAtOnce() =
        runTest {
            val history = FakeHistory({ recentMessages(privmsg(-60), privmsg(-30)) })
            val rig = Rig(this, history = history, picture = picture).start().greet()
            assertEquals(listOf("m--60", "m--30"), rig.ids)
        }

    /** Ten minutes, with a busy chat and a connection that drops on the way. */
    @Test
    fun chatRunsOnDuringALongPauseAndKeepsWithinItsLimits() =
        runTest {
            val missed = (290..301).map { privmsg(it) }.toTypedArray()
            val history = FakeHistory({ recentMessages() }, { recentMessages(*missed) })
            val rig = Rig(this, history = history, picture = picture).start()
            plays(0)
            plays(1, Motion.PAUSED)
            for (second in 2..600) {
                if (second * 1000L > currentTime) advanceTimeBy(second * 1000L - currentTime)
                when (second) {
                    300 -> rig.transport.last.drop()
                    301 -> Unit
                    else -> rig.transport.last.send(privmsg(second))
                }
                runCurrent()
                // A second of the batch and a look later than the picture would have been there.
                if (second == 200) assertEquals((2..190).map { "m-$it" }, rig.ids.take(189))
            }
            val ids = rig.ids.filter { it.startsWith("m-") }
            assertEquals(ids.distinct(), ids)
            assertTrue(ids.last() in listOf("m-590", "m-591", "m-592"), ids.last())
            val numbers = ids.map { it.removePrefix("m-").toInt() }
            assertEquals((numbers.first()..numbers.last()).toList(), numbers)
            // Play: nothing waits, and nothing comes again.
            plays(601)
            plays(602)
            advanceTimeBy(250.milliseconds)
            runCurrent()
            val after = rig.ids.filter { it.startsWith("m-") }
            assertEquals(after.distinct(), after)
            assertEquals("m-594", after.last())
        }
}
