package io.github.kemurixd.lurk.platform.twitch.notices

import io.github.kemurixd.lurk.chat.ChatEvent
import io.github.kemurixd.lurk.chat.Heartbeat
import io.github.kemurixd.lurk.chat.NoticeUpdate
import io.github.kemurixd.lurk.core.model.HypeTrain
import io.github.kemurixd.lurk.core.model.Poll
import io.github.kemurixd.lurk.core.model.PollChoice
import io.github.kemurixd.lurk.core.model.Prediction
import io.github.kemurixd.lurk.core.model.PredictionOutcome
import io.github.kemurixd.lurk.core.model.PredictionState
import io.github.kemurixd.lurk.platform.twitch.chat.FakeIrcConnector
import io.github.kemurixd.lurk.platform.twitch.chat.chatConfig
import io.github.kemurixd.lurk.platform.twitch.discovery.discoveryRig
import io.github.kemurixd.lurk.platform.twitch.discovery.reply
import io.github.kemurixd.lurk.platform.twitch.fixture
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val FRAMES = fixture("notices/events.jsonl").trim().lines()
private const val WELCOME = 0
private const val KEEPALIVE = 1

/** The fixtures were recorded signed out, and everything that names somebody was replaced. */
@OptIn(ExperimentalCoroutinesApi::class)
class TwitchNoticesTest {
    /** The device's clock is two minutes ahead of Twitch's. */
    private val service = Instant.parse("2026-11-07T18:00:00Z")
    private val ahead = 2.minutes

    private val asked = mutableListOf<HttpRequestData>()
    private val got = mutableListOf<NoticeUpdate>()
    private val connector = FakeIrcConnector()
    private var over = false

    private suspend fun TestScope.follow(
        body: String = fixture("notices/standing.json"),
        status: HttpStatusCode = HttpStatusCode.OK,
    ) {
        val rig =
            discoveryRig(signedIn = true) {
                asked += it
                reply(body, status)
            }
        val clock =
            object : Clock {
                override fun now(): Instant = service + ahead
            }
        val source =
            TwitchNotices(
                rig.gql,
                connector,
                chatConfig,
                "1000001",
                clock,
                Heartbeat(quietFor = 30.seconds, time = testTimeSource),
            )
        backgroundScope.launch {
            source.updates().collect { got += it }
            over = true
        }
        runCurrent()
    }

    private fun TestScope.receive(vararg frames: Int) {
        frames.forEach {
            connector.connections
                .last()
                .inbound
                .trySend(FRAMES[it])
        }
        runCurrent()
    }

    private fun topics() =
        connector.connections.last().sent.map {
            val subscribe =
                Json
                    .parseToJsonElement(it)
                    .jsonObject
                    .getValue("subscribe")
                    .jsonObject
            subscribe
                .getValue("pubsub")
                .jsonObject
                .getValue("topic")
                .jsonPrimitive.content
        }

    /** Each subscription is answered under its own id. */
    private fun TestScope.answerSubscriptions() {
        val connection = connector.connections.last()
        connection.sent.toList().forEach {
            val id =
                Json
                    .parseToJsonElement(it)
                    .jsonObject
                    .getValue("id")
                    .jsonPrimitive.content
            connection.inbound.trySend(
                """{"subscribeResponse":{"result":"ok"},"parentId":"$id","type":"subscribeResponse"}""",
            )
        }
        runCurrent()
    }

    private val changes get() = got.filterIsInstance<NoticeUpdate.Changed>().map { it.event }

    private val poll =
        Poll(
            "10000000-0000-4000-8000-000000000201",
            "Which game next?",
            listOf(
                PollChoice("10000000-0000-4000-8000-000000000211", "The red one", 70),
                PollChoice("10000000-0000-4000-8000-000000000212", "The blue one", 45),
            ),
            endsAt = Instant.parse("2026-11-07T18:03:00Z") + ahead,
        )
    private val prediction =
        Prediction(
            "10000000-0000-4000-8000-000000000220",
            "Win or lose?",
            listOf(
                PredictionOutcome("10000000-0000-4000-8000-000000000221", "Win", 14242, 10),
                PredictionOutcome("10000000-0000-4000-8000-000000000222", "Lose", 22824, 5),
            ),
            endsAt = Instant.parse("2026-11-07T18:04:00Z") + ahead,
        )
    private val train =
        HypeTrain(
            "10000000-0000-4000-8000-000000000230",
            level = 5,
            points = 1202,
            goal = 3000,
            endsAt = Instant.parse("2026-11-07T18:04:40Z") + ahead,
        )

    @Test
    fun itSubscribesSignedOutAndOnlyThenAsksWhatStands() =
        runTest {
            follow()
            assertEquals("wss://hermes.twitch.tv/v1?clientId=web-client-id", connector.urls.single())
            assertEquals(emptyList(), connector.connections.last().sent, "not before the welcome")
            receive(WELCOME)
            val topics =
                listOf("polls", "predictions-channel-v1", "hype-train-events-v2", "pinned-chat-updates-v1")
            assertEquals(topics.map { "$it.1000001" }, topics())
            assertEquals(0, asked.size)
            answerSubscriptions()
            assertFalse("Authorization" in asked.single().headers, "never with the account")
            val stands = assertIs<NoticeUpdate.Standing>(got.single()).events
            assertEquals(4, stands.size)
            assertTrue(ChatEvent.PollChanged(poll) in stands)
            assertTrue(ChatEvent.PredictionChanged(prediction.copy(state = PredictionState.LOCKED)) in stands)
            assertTrue(ChatEvent.TrainChanged(train) in stands)
            checkPin(assertIs(stands.single { it is ChatEvent.Pinned }))
        }

    @Test
    fun pollsPredictionsAndTrainsFollow() =
        runTest {
            follow()
            receive(WELCOME, KEEPALIVE, 2, 3, 4)
            val ended =
                poll.copy(
                    choices = poll.choices.zip(listOf(121, 62)) { choice, n -> choice.copy(votes = n) },
                    isOver = true,
                )
            assertEquals(listOf(poll, ended, null).map(ChatEvent::PollChanged), changes)
            got.clear()
            receive(5, 6, 7)
            val locked = prediction.copy(state = PredictionState.LOCKED)
            val known = prediction.copy(state = PredictionState.RESOLVED, winner = prediction.outcomes[0].id)
            assertEquals(listOf(prediction, locked, known).map(ChatEvent::PredictionChanged), changes)
            got.clear()
            receive(8, 9, 10, 11)
            val next =
                train.copy(
                    level = 6,
                    points = 702,
                    goal = 3700,
                    endsAt =
                        Instant.parse("2026-11-07T18:05:00Z") + ahead,
                )
            assertEquals(listOf(train, next, null).map(ChatEvent::TrainChanged), changes)
        }

    @Test
    fun pinsComeChangeAndGo() =
        runTest {
            follow()
            receive(WELCOME, 12, 13, 14, 15)
            checkPin(assertIs(changes[0]))
            val pin = "10000000-0000-4000-8000-000000000240"
            val rest =
                listOf(ChatEvent.PinChanged(pin, 300.seconds), ChatEvent.PinChanged(pin, null), ChatEvent.Unpinned(pin))
            assertEquals(rest, changes.drop(1))
        }

    private fun checkPin(pin: ChatEvent.Pinned) {
        assertEquals("10000000-0000-4000-8000-000000000240", pin.id)
        assertEquals("User_0007", pin.by)
        assertEquals(20.minutes, pin.lasts)
        val message = pin.message
        assertEquals("10000000-0000-4000-8000-000000000241", message.id)
        assertEquals("\uD83D\uDE00 @user_0004 is on PogChamp", message.text)
        assertEquals(Instant.parse("2026-11-07T17:59:56Z"), message.sentAt)
        assertEquals(
            listOf("1000002", "user_0002", "User_0002"),
            message.sender?.run { listOf(id, login, displayName) },
        )
        assertEquals(
            listOf("moderator/1", "subscriber/12"),
            message.sender?.badges?.map { "${it.setId}/${it.version}" },
        )
        val emote = message.nativeEmotes.single()
        assertEquals("PogChamp", message.text.substring(emote.start, emote.end))
        assertEquals("emotesv2_00000000000000000000000000000001", emote.emote.id)
    }

    @Test
    fun nothingStandsOnAQuietChannel() =
        runTest {
            val none =
                """[{"data":{"user":{"id":"1","viewablePoll":null,"channel":{"activePredictionEvents":[],""" +
                    """"lockedPredictionEvents":[],"hypeTrain":{"execution":null},"pinnedChatMessages":{"edges":[]}}}}}]"""
            follow(none)
            receive(WELCOME)
            answerSubscriptions()
            val expected =
                listOf(
                    ChatEvent.PollChanged(null),
                    ChatEvent.PredictionChanged(null),
                    ChatEvent.TrainChanged(null),
                    ChatEvent.Unpinned(null),
                )
            assertEquals(listOf<NoticeUpdate>(NoticeUpdate.Standing(expected)), got)
        }

    @Test
    fun theChangesComeThroughWhenWhatStandsCantBeHad() =
        runTest {
            follow(status = HttpStatusCode.InternalServerError)
            receive(WELCOME)
            answerSubscriptions()
            receive(2)
            assertEquals(listOf<ChatEvent>(ChatEvent.PollChanged(poll)), changes)
            assertFalse(over)
        }

    @Test
    fun subscriptionsThatAreNeverAnsweredDontHoldItUp() =
        runTest {
            follow()
            receive(WELCOME)
            advanceTimeBy(6.seconds)
            runCurrent()
            assertIs<NoticeUpdate.Standing>(got.single())
        }

    @Test
    fun aQuietConnectionEndsAndIsClosed() =
        runTest {
            follow()
            receive(WELCOME)
            advanceTimeBy(20.seconds)
            receive(KEEPALIVE)
            advanceTimeBy(20.seconds)
            runCurrent()
            assertFalse(over)
            advanceTimeBy(20.seconds)
            runCurrent()
            assertTrue(over)
            assertTrue(connector.connections.single().closed)
        }

    @Test
    fun whatItCantReadIsSkipped() =
        runTest {
            follow()
            receive(WELCOME)
            connector.connections
                .last()
                .inbound
                .trySend("not json")
            connector.connections
                .last()
                .inbound
                .trySend("""{"type":"notification","notification":{"pubsub":"{"}}""")
            connector.connections
                .last()
                .inbound
                .trySend("""{"type":"notification","notification":{"pubsub":"[]"}}""")
            receive(2)
            assertEquals(1, changes.size)
        }
}
