package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ChatEvent
import io.github.kemurixd.lurk.chat.ChatParsers
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.HypeTrain
import io.github.kemurixd.lurk.core.model.Poll
import io.github.kemurixd.lurk.core.model.PollChoice
import io.github.kemurixd.lurk.core.model.Prediction
import io.github.kemurixd.lurk.core.model.PredictionOutcome
import io.github.kemurixd.lurk.core.model.PredictionState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val KICKS =
    """{"push":{"channel":"channel_1","pub":{"data":{"event":"KicksGifted","data":"{\"gift_transaction_id\":\"g1\",""" +
        """\"message\":\"a loud hello\",\"sender\":{\"id\":7,\"username\":\"user_g\"},\"gift\":{\"gift_id\":\"x\",""" +
        """\"amount\":500,\"pinned_time\":600000000000},\"created_at\":\"2026-11-07T18:00:00Z\"}"}}}}"""

class ChatNoticesTest {
    private val poll =
        Poll(
            "poll-1",
            "Which one?",
            listOf(PollChoice("a", "This", 2), PollChoice("b", "That", 1), PollChoice("c", "None", 0)),
            endsAt = EPOCH + 5.minutes,
        )
    private val prediction =
        Prediction(
            "bet-1",
            "Will it?",
            listOf(PredictionOutcome("y", "Yes", 300, 4), PredictionOutcome("n", "No", 100, 2)),
            endsAt = EPOCH + 2.minutes,
        )

    private fun TestScope.watching(vararg events: ChatEvent): ChatRig {
        val rig = ChatRig(this)
        rig.look()
        rig.openStream(A)
        rig.open.single().say(1)
        rig.wait()
        rig.notices.stands(*events)
        rig.wait()
        return rig
    }

    private fun pinned(
        id: String,
        lasts: Duration? = null,
    ): ChatEvent.Pinned {
        val line =
            "@display-name=User_M;id=m-$id;room-id=1;tmi-sent-ts=1794074400000;user-id=u9 " +
                ":user_m!user_m@user_m.tmi.twitch.tv PRIVMSG #a :read this"
        val message = (ChatParsers.twitch.parse(line).single() as ChatEvent.Message).message
        return ChatEvent.Pinned(message, id, by = "User_B", lasts = lasts)
    }

    private val ChatRig.kinds get() = state.notices.map { it.id }

    @Test
    fun whatStandsIsReadyToDraw() =
        runTest {
            val train = HypeTrain("train-1", level = 5, points = 1202, goal = 3000, endsAt = EPOCH + 4.minutes)
            val rig =
                watching(
                    ChatEvent.PollChanged(poll),
                    ChatEvent.PredictionChanged(prediction),
                    ChatEvent.TrainChanged(train),
                    pinned("p1", 20.minutes),
                )
            val (pin, vote, bet) = rig.state.notices
            assertIs<ChatNotice.Pin>(pin)
            assertEquals(listOf(ChatPiece.Text("read this")), pin.row.pieces)
            assertEquals(listOf("User_M", "User_B", false), listOf(pin.row.author?.name, pin.by, pin.paid))
            assertEquals(ChatHighlight.PINNED_MESSAGES, pin.switch)
            assertIs<ChatNotice.Poll>(vote)
            assertEquals(listOf<Int?>(67, 33, 0), vote.choices.map { it.percent })
            assertEquals(poll.endsAt, vote.endsAt)
            assertIs<ChatNotice.Prediction>(bet)
            assertEquals(listOf<Int?>(75, 25), bet.outcomes.map { it.percent })
            assertEquals(ChatNotice.HypeTrain("train-1", 5, 40, train.endsAt), rig.state.notices[3])
        }

    @Test
    fun oneThatIsDismissedStaysAwayAndTheNextOneShows() =
        runTest {
            val rig = watching(ChatEvent.PollChanged(poll), pinned("p1"))
            val rows = rig.state.rows
            rig.choices.dismiss("pin:p1")
            rig.wait()
            assertEquals(listOf("poll-1"), rig.kinds)
            assertSame(rows, rig.state.rows)
            rig.choices.restore("pin:p1")
            rig.wait()
            assertEquals(listOf("pin:p1", "poll-1"), rig.kinds)

            rig.choices.dismiss("pin:p1")
            rig.choices.dismiss("poll-1")
            rig.notices.changes(ChatEvent.PollChanged(poll.copy(isOver = true)))
            rig.wait()
            assertEquals(emptyList(), rig.kinds)
            rig.notices.changes(pinned("p2"))
            rig.notices.changes(ChatEvent.PollChanged(poll.copy(id = "poll-2")))
            rig.wait()
            assertEquals(listOf("pin:p2", "poll-2"), rig.kinds)

            // Also after the stream was closed: the pin of a channel can stand for days.
            rig.openStream(null)
            rig.wait()
            rig.openStream(A)
            rig.open.single().say(1)
            rig.wait()
            rig.notices.stands(pinned("p1"))
            rig.wait()
            assertEquals(emptyList(), rig.kinds)
        }

    @Test
    fun aLineInTheChatCanBeDismissedToo() =
        runTest {
            val rig = watching()
            rig.open.single().say(2)
            rig.wait()
            val second = rig.state.rows[1]
            rig.choices.dismiss("streamer_a-1")
            rig.wait()
            assertSame(second, rig.state.rows.single())
            val rows = rig.state.rows
            rig.notices.changes(ChatEvent.PollChanged(poll))
            rig.wait()
            assertSame(rows, rig.state.rows)
            rig.choices.restore("streamer_a-1")
            rig.wait()
            assertEquals(listOf("streamer_a-1", "streamer_a-2"), rig.ids)
        }

    @Test
    fun aTypeThatIsTurnedOffIsGoneAtOnceAndComesBack() =
        runTest {
            val rig = watching(ChatEvent.PollChanged(poll), ChatEvent.PredictionChanged(prediction), pinned("p1"))
            val type =
                rig.state.notices
                    .last()
                    .switch
            rig.choices.change(ChatSettingsIntent.SetHighlight(type, false))
            rig.wait()
            assertEquals(listOf("pin:p1"), rig.kinds)
            rig.choices.change(ChatSettingsIntent.SetHighlight(type, true))
            rig.wait()
            assertEquals(3, rig.kinds.size)
            assertEquals(1, rig.lines.size)
        }

    @Test
    fun theyLeaveWhenTheirTimeIsOver() =
        runTest {
            val train = HypeTrain("train-1", 1, 0, 100, endsAt = EPOCH + 1.minutes)
            val rig = watching(ChatEvent.TrainChanged(train), pinned("p1", 3.minutes), ChatEvent.PollChanged(poll))
            rig.wait(70.seconds)
            assertEquals(listOf("pin:p1", "poll-1"), rig.kinds)
            rig.wait(2.minutes)
            assertEquals(listOf("poll-1"), rig.kinds)
        }

    @Test
    fun whatCameOutCanBeReadForAMinute() =
        runTest {
            val rig = watching(ChatEvent.PollChanged(poll), ChatEvent.PredictionChanged(prediction))
            rig.notices.changes(ChatEvent.PollChanged(poll.copy(isOver = true)))
            rig.notices.changes(
                ChatEvent.PredictionChanged(prediction.copy(state = PredictionState.RESOLVED, winner = "n")),
            )
            rig.wait(50.seconds)
            val (vote, bet) = rig.state.notices
            assertIs<ChatNotice.Poll>(vote)
            assertIs<ChatNotice.Prediction>(bet)
            assertEquals(listOf(true, false, false), vote.choices.map { it.won })
            assertEquals(listOf(false, true), bet.outcomes.map { it.won })
            rig.wait(15.seconds)
            assertEquals(emptyList(), rig.kinds)
        }

    @Test
    fun withoutResultsNobodyLeads() =
        runTest {
            val rig = watching(ChatEvent.PollChanged(poll.withoutResults()))
            val vote = assertIs<ChatNotice.Poll>(rig.state.notices.single())
            assertEquals(List(3) { null to false }, vote.choices.map { it.percent to it.won })
        }

    @Test
    fun aGiftOnKickPinsItsMessageForAWhile() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(KICK)
            rig.open.single().send(KICKS)
            rig.wait()
            val pin = assertIs<ChatNotice.Pin>(rig.state.notices.single())
            assertEquals(listOf(true, ChatHighlight.KICKS), listOf(pin.paid, pin.switch))
            assertEquals(Instant.parse("2026-11-07T18:10:00Z"), pin.endsAt)
            rig.choices.dismiss(pin.id)
            rig.wait()
            assertEquals(emptyList(), rig.kinds)
            assertEquals(1, rig.state.rows.size, "its line in the chat stays")
        }

    @Test
    fun onlyTheNewestDismissalsAreKept() =
        runTest {
            val rig = watching()
            repeat(300) { rig.choices.dismiss("n$it") }
            rig.wait()
            assertEquals((100..299).map { "n$it" }.toSet(), rig.choices.dismissed.first())
        }
}
