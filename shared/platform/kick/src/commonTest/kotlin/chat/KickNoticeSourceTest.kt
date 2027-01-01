package io.github.kemurixd.lurk.platform.kick.chat

import io.github.kemurixd.lurk.chat.ChatEvent
import io.github.kemurixd.lurk.chat.NoticeUpdate
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.model.PredictionState
import io.github.kemurixd.lurk.platform.kick.api.Rig
import io.github.kemurixd.lurk.platform.kick.api.json
import io.github.kemurixd.lurk.platform.kick.api.mockEngine
import io.github.kemurixd.lurk.platform.kick.fixture
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class KickNoticeSourceTest {
    private val asked = mutableListOf<String>()
    private val got = mutableListOf<NoticeUpdate>()
    private var end: Result<Unit>? = null

    /** A null [room] or [prediction] is a server that fails. */
    private fun TestScope.follow(
        room: String?,
        prediction: String?,
    ) {
        val api =
            Rig(
                mockEngine { request ->
                    asked += request.url.encodedPath
                    val body = if (request.url.encodedPath.endsWith("/chatroom")) room else prediction
                    json(body ?: "{}", if (body == null) HttpStatusCode.InternalServerError else HttpStatusCode.OK)
                },
            ).api
        backgroundScope.launch {
            end = runCatching { KickNoticeSource(api, "streamer1").updates().collect { got += it } }
        }
        runCurrent()
    }

    private val stands get() = assertIs<NoticeUpdate.Standing>(got.single()).events

    @Test
    fun itAsksOnceForWhatStandsAndLeavesTheChangesToTheChat() =
        runTest {
            follow(fixture("notices/chatroom.json"), fixture("notices/prediction.json"))
            val paths = setOf("/api/v2/channels/streamer1/chatroom", "/api/v2/channels/streamer1/predictions/latest")
            assertEquals(paths, asked.toSet())
            val rules = mapOf("slow" to "3", "followers-only" to "60", "subs-only" to "0", "emote-only" to "0")
            assertEquals(ChatEvent.RoomState(rules), stands.single { it is ChatEvent.RoomState })
            val pin = assertIs<ChatEvent.Pinned>(stands.single { it is ChatEvent.Pinned })
            assertEquals(listOf("pinned text", "User_0299"), listOf(pin.message.text, pin.by))
            assertNull(pin.lasts)
            val event = assertIs<ChatEvent.PredictionChanged>(stands.single { it is ChatEvent.PredictionChanged })
            assertEquals("Will they win?", event.prediction?.title)
            assertEquals(PredictionState.LOCKED, event.prediction?.state)
            assertNull(end, "it goes on, or it would be asked again")
        }

    @Test
    fun theLastPredictionDoesntStandOnceItIsOver() =
        runTest {
            val over = fixture("notices/prediction.json").replace("LOCKED", "RESOLVED")
            val room = """{"id":1000100,"slow_mode":{"enabled":false,"message_interval":0},"pinned_message":null}"""
            follow(room, over)
            val rules = mapOf("slow" to "0", "followers-only" to "-1", "subs-only" to "0", "emote-only" to "0")
            val expected =
                setOf(ChatEvent.RoomState(rules), ChatEvent.Unpinned(null), ChatEvent.PredictionChanged(null))
            assertEquals(expected, stands.toSet())
        }

    @Test
    fun aChannelThatNeverHadAPrediction() =
        runTest {
            follow(fixture("notices/chatroom.json"), """{"data":null,"message":"Success"}""")
            assertEquals(ChatEvent.PredictionChanged(null), stands.single { it is ChatEvent.PredictionChanged })
        }

    /** What could be had shows, and the rest is asked for again later. */
    @Test
    fun oneThatFailsDoesntTakeTheOtherWithIt() =
        runTest {
            follow(null, fixture("notices/prediction.json"))
            assertIs<ChatEvent.PredictionChanged>(stands.single())
            assertIs<LurkException>(end?.exceptionOrNull())
            assertFalse(asked.isEmpty())
        }
}
