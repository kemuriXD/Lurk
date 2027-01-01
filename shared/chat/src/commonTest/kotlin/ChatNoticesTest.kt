package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.model.HypeTrain
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Poll
import io.github.kemurixd.lurk.core.model.PollChoice
import io.github.kemurixd.lurk.core.model.Prediction
import io.github.kemurixd.lurk.core.model.PredictionOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

internal fun poll(
    votes: Int?,
    id: String = "poll-1",
) = Poll(id, "Which one?", listOf(PollChoice("a", "This", votes), PollChoice("b", "That", votes)), endsAt = null)

/** What stands above the chat, in a whole session. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatNoticesTest {
    private class Notices : NoticeSource {
        val asked = mutableListOf<Channel<NoticeUpdate>>()
        var closed = 0

        override fun updates(): Flow<NoticeUpdate> =
            flow {
                val updates = Channel<NoticeUpdate>(Channel.UNLIMITED).also { asked += it }
                try {
                    emitAll(updates.consumeAsFlow())
                } finally {
                    closed++
                }
            }

        fun stands(vararg events: ChatEvent) {
            asked.last().trySend(NoticeUpdate.Standing(events.toList()))
        }

        fun changes(event: ChatEvent) {
            asked.last().trySend(NoticeUpdate.Changed(event))
        }
    }

    private val source = Notices()
    private val train = HypeTrain("train-1", level = 2, points = 50, goal = 100, endsAt = null)
    private val prediction = Prediction("bet-1", "Will it?", listOf(PredictionOutcome("y", "Yes", 10, 1)), null)

    private val Rig.notices get() = state.notices

    @Test
    fun whatStandsAndWhatChangesIsShown() =
        runTest {
            val rig = Rig(this, notices = source).start()
            assertEquals(0, source.asked.size, "only once there is a chat")
            rig.greet()
            source.stands(
                ChatEvent.PollChanged(poll(1)),
                ChatEvent.PredictionChanged(null),
                ChatEvent.TrainChanged(train),
            )
            runCurrent()
            assertEquals(StandingNotices(poll = poll(1), train = train), rig.notices)
            source.changes(ChatEvent.PollChanged(poll(2)))
            source.changes(ChatEvent.PredictionChanged(prediction))
            source.changes(ChatEvent.TrainChanged(null))
            runCurrent()
            assertEquals(StandingNotices(poll = poll(2), prediction = prediction), rig.notices)
        }

    @Test
    fun whatStoodWhenAskedLosesAgainstWhatHasChangedSince() =
        runTest {
            val rig = Rig(this, notices = source).start().greet()
            source.changes(ChatEvent.PollChanged(poll(5)))
            source.changes(ChatEvent.PredictionChanged(null))
            source.stands(
                ChatEvent.PollChanged(poll(4)),
                ChatEvent.PredictionChanged(prediction),
                ChatEvent.TrainChanged(train),
            )
            runCurrent()
            assertEquals(StandingNotices(poll = poll(5), train = train), rig.notices)
        }

    @Test
    fun whatTheChatSaysCountsAsAChangeToo() =
        runTest {
            val rig = Rig(this, Platform.KICK, notices = source).start().greet()
            rig.transport.last.send(kickFrame(25))
            rig.flush()
            source.stands(ChatEvent.Pinned(message("old")), ChatEvent.RoomState(mapOf("slow" to "5")))
            runCurrent()
            assertNull(rig.notices.pin)
            assertEquals(5, rig.state.room.slowSeconds)
        }

    @Test
    fun theyAreAskedForAgainWithEveryConnectionAndNotWithoutOne() =
        runTest {
            val rig = Rig(this, notices = source).start().greet()
            source.changes(ChatEvent.PollChanged(poll(1)))
            runCurrent()
            rig.wanted.value = false
            runCurrent()
            assertEquals(1, source.closed)
            assertEquals(poll(1), rig.notices.poll)
            rig.wanted.value = true
            runCurrent()
            rig.greet()
            assertEquals(2, source.asked.size)
            source.stands(ChatEvent.PollChanged(null))
            runCurrent()
            assertNull(rig.notices.poll)
        }

    @Test
    fun aSourceThatFailsIsAskedAgainLessAndLessOftenAndChatGoesOn() =
        runTest {
            val rig = Rig(this, notices = source).start().greet()
            repeat(20) {
                source.asked.last().close(LurkException(LurkError.Offline))
                advanceTimeBy(5.minutes)
                runCurrent()
            }
            assertEquals(21, source.asked.size)
            rig.transport.last.send(privmsg(1))
            rig.flush()
            assertEquals(listOf("m-1"), rig.ids)
            assertEquals(ConnectionState.CONNECTED, rig.state.connection)
        }

    @Test
    fun aPinEndsWhenItsTimeIsOver() =
        runTest {
            val rig = Rig(this, notices = source).start().greet()
            val now = Instant.fromEpochMilliseconds(CLOCK_BASE_MS + testScheduler.currentTime)
            source.changes(ChatEvent.Pinned(message("m"), id = "pin-1", by = "User_B", lasts = 20.minutes))
            runCurrent()
            val pin = rig.notices.pin
            assertEquals(listOf("pin-1", "User_B", now + 20.minutes), listOf(pin?.id, pin?.by, pin?.endsAt))
            source.changes(ChatEvent.PinChanged("pin-other", 1.minutes))
            source.changes(ChatEvent.PinChanged("pin-1", null))
            runCurrent()
            assertEquals(pin?.copy(endsAt = null), rig.notices.pin)
            source.changes(ChatEvent.Unpinned("pin-other"))
            runCurrent()
            assertEquals("pin-1", rig.notices.pin?.id)
            source.changes(ChatEvent.Unpinned("pin-1"))
            runCurrent()
            assertNull(rig.notices.pin)
        }

    /** Line 29 is a gift that pins its message for ten minutes, line 16 one that doesn't. */
    @Test
    fun aGiftThatPinsItsMessageStandsToo() =
        runTest {
            val rig = Rig(this, Platform.KICK).start().greet()
            rig.transport.last.send(kickFrame(16), kickFrame(29))
            rig.flush()
            val paid = rig.notices.paid.single()
            assertEquals("a loud hello", paid.item.message.text)
            assertEquals(paid.item.message.sentAt + 10.minutes, paid.endsAt)
            assertEquals(2, rig.state.items.size)
            rig.transport.last.send(kickFrame(29))
            rig.flush()
            assertEquals(1, rig.notices.paid.size)
        }

    @Test
    fun noMoreThanAFewPaidPinsStand() =
        runTest {
            val rig = Rig(this, Platform.KICK).start().greet()
            repeat(30) { n -> rig.transport.last.send(kickFrame(29).replace("000000000029", "0000000001" + (10 + n))) }
            rig.flush()
            assertEquals(
                (20..29).map { "10000000-0000-4000-8000-0000000001${10 + it}" },
                rig.notices.paid.map { it.id },
            )
        }

    private fun message(text: String) =
        (ChatParsers.twitch.parse(privmsg(1, text)).single() as ChatEvent.Message).message
}
