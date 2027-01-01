package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.Motion
import io.github.kemurixd.lurk.chat.PictureReport
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Badge
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.testing.testChannel
import io.github.kemurixd.lurk.platform.api.BadgeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val EMOTE_SET =
    """{"emotes":[{"id":"e1","name":"Wave","data":{"id":"e1","host":{"url":"//cdn.example/e1",""" +
        """"files":[{"name":"1x.webp","format":"WEBP","width":64,"height":32}]}}}]}"""
private val SEVEN_TV_USER = """{"emote_set":{"id":"s1",${EMOTE_SET.drop(1)}}"""

class ChatFeedTest {
    @Test
    fun opensWithTheStreamAndClosesWithIt() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            assertEquals(ChatUiState(), rig.state)
            val before = rig.running()

            rig.openStream(A)
            assertEquals(ChatConnection.JOINING, rig.state.connection)
            assertEquals(A, rig.state.channel)
            rig.open.single().say(1)
            rig.wait()
            assertEquals(ChatConnection.CONNECTED, rig.state.connection)
            assertEquals(listOf("streamer_a-1"), rig.ids)
            assertTrue(rig.state.atLive)

            rig.openStream(null)
            assertEquals(ChatUiState(), rig.state)
            assertEquals(emptyList(), rig.open)
            assertEquals(before, rig.running(), "nothing goes on running")
        }

    @Test
    fun nothingConnectsUntilSomebodyLooks() =
        runTest {
            val rig = ChatRig(this)
            rig.openStream(A)
            rig.wait(10.minutes)
            assertEquals(0, rig.lines.size)
            assertEquals(0, rig.twitch.channelCalls)
            assertEquals(emptyList(), rig.emoteRequests)

            rig.look()
            assertEquals(1, rig.open.size)
        }

    @Test
    fun aQuickWayThereAndBackLeavesOneConnection() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(A)
            rig.open.single().say(1)
            rig.openStream(B)
            rig.open.single().say(1)
            rig.openStream(A)
            rig.wait(5.seconds)

            assertEquals(listOf("streamer_a"), rig.open.map { it.login })
            rig.open.single().say(2)
            rig.wait()
            assertEquals(listOf("streamer_a-2"), rig.ids)
        }

    @Test
    fun nothingOfTheOldChannelShowsInTheNewOne() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(A)
            rig.open.single().say(1)
            rig.wait()
            // Still on its way to the list when the channel changes.
            rig.open.single().say(2)
            rig.openStream(B)
            rig.open.single().say(1)
            rig.wait(5.seconds)

            val ofB = rig.seen.filter { it.channel == B }
            assertTrue(ofB.all { state -> state.rows.all { it.id.startsWith("streamer_b") } })
            assertEquals(listOf("streamer_b-1"), rig.ids)
        }

    @Test
    fun theSameChannelOpenedAgainGoesOn() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(A)
            rig.watched.value = Watched(A, atLive = false)
            rig.wait()
            assertEquals(1, rig.lines.size)
            assertTrue(!rig.state.atLive)
        }

    @Test
    fun aFailedLookupIsSaidAndTriedAgain() =
        runTest {
            val rig = ChatRig(this)
            rig.twitch.channel = { Outcome.Failure(LurkError.Timeout) }
            rig.look()
            rig.openStream(A)
            assertEquals(ChatConnection.CANT_CONNECT, rig.state.connection)
            assertEquals(1, rig.twitch.channelCalls)
            rig.wait(2.minutes)
            assertEquals(ChatConnection.CANT_CONNECT, rig.state.connection)
            assertTrue(rig.twitch.channelCalls in 4..30, "${rig.twitch.channelCalls} lookups in two minutes")
            assertEquals(0, rig.lines.size)

            rig.twitch.channel = { Outcome.Success(testChannel(it.platform, it.login)) }
            rig.wait(30.seconds)
            assertEquals(ChatConnection.JOINING, rig.state.connection)
            assertEquals(1, rig.open.size)
        }

    @Test
    fun aLookupThatFailsWithoutTheNetworkIsTriedOnceItIsBack() =
        runTest {
            val rig = ChatRig(this)
            rig.network.isOnline.value = false
            rig.lookupError = LurkError.Offline
            rig.look()
            rig.openStream(A)
            rig.wait(10.minutes)
            assertEquals(ChatConnection.CANT_CONNECT, rig.state.connection)
            rig.lookupError = null
            val calls = rig.twitch.channelCalls
            rig.network.isOnline.value = true
            runCurrent()
            assertEquals(calls + 1, rig.twitch.channelCalls)
            assertEquals(1, rig.open.size)
        }

    @Test
    fun anAppInTheBackgroundHasNoConnection() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(A)
            rig.open.single().say(1, at = EPOCH)
            rig.wait()
            val answers =
                ArrayDeque(listOf("""{"messages":[]}"""))
            rig.history = { answers.removeFirstOrNull() ?: """{"messages":[]}""" }

            rig.feed.appLeft()
            runCurrent()
            assertEquals(emptyList(), rig.open)
            rig.wait(30.minutes)
            assertEquals(1, rig.lines.size)
            assertEquals(listOf("streamer_a-1"), rig.ids, "what was there stays")
            val requests = rig.emoteRequests.size
            val shownBefore = rig.seen.size

            rig.feed.appReturned()
            runCurrent()
            val line = rig.open.single()
            (2..500).forEach { line.say(it, at = EPOCH + 30.minutes) }
            rig.wait(5.seconds)
            assertEquals(500, rig.ids.size)
            val lists = rig.seen.drop(shownBefore).map { it.rows }
            val changes = lists.zipWithNext().count { (before, after) -> before !== after }
            assertTrue(changes <= 3, "one change, not one per message: $changes")
            assertEquals(ChatConnection.CONNECTED, rig.state.connection)
            assertTrue(rig.emoteRequests.size >= requests)
        }

    @Test
    fun leftBeforeItHadConnected() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.feed.appLeft()
            rig.openStream(A)
            rig.wait(1.minutes)
            assertEquals(0, rig.twitch.channelCalls)
            rig.feed.appReturned()
            runCurrent()
            assertEquals(1, rig.open.size)
        }

    @Test
    fun aShortLookAwayChangesNothing() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(A)
            // A screen that is drawn again stops looking for a moment.
            rig.lookAway()
            rig.wait(1.seconds)
            rig.look()
            rig.wait(10.seconds)
            assertEquals(1, rig.lines.size)
            assertEquals(1, rig.open.size)

            rig.lookAway()
            rig.wait(6.seconds)
            assertEquals(emptyList(), rig.open)
        }

    @Test
    fun emotesThatComeLateChangeTheRow() =
        runTest {
            val rig = ChatRig(this)
            rig.emoteReply =
                { url -> if ("7tv.io/v3/users" in url) SEVEN_TV_USER else null }
            rig.twitch.badges =
                BadgeSource {
                    delay(3.seconds)
                    mapOf("moderator/1" to Badge("moderator", "1", "Moderator", "https://x/mod"))
                }
            rig.look()
            rig.openStream(A)
            rig.open.single().say(1, "Wave")
            rig.wait()
            val piece =
                rig.state.rows
                    .single()
                    .pieces
                    .single() as ChatPiece.Emote
            assertEquals(64 to 32, piece.picture.width to piece.picture.height)
            val row = rig.state.rows.single()
            rig.open.single().say(2, "hello")
            rig.wait()
            assertSame(row, rig.state.rows.first())
        }

    @Test
    fun aFailedBadgeSourceIsTriedAgainAndStopsNothing() =
        runTest {
            val rig = ChatRig(this)
            var calls = 0
            rig.twitch.badges =
                BadgeSource {
                    if (calls++ < 2) throw LurkException(LurkError.Timeout)
                    mapOf("moderator/1" to Badge("moderator", "1", "Moderator", "https://x/mod"))
                }
            rig.look()
            rig.openStream(A)
            rig.open.single().send(
                "@badges=moderator/1;display-name=user_a;id=m;room-id=1;tmi-sent-ts=1794074400000;user-id=u1 " +
                    ":user_a!user_a@user_a.tmi.twitch.tv PRIVMSG #a :hi",
            )
            rig.wait()
            rig.wait(1.minutes)
            assertEquals(3, calls)
            assertEquals(
                "Moderator",
                rig.state.rows
                    .single()
                    .author
                    ?.badges
                    ?.single()
                    ?.title,
            )
        }

    @Test
    fun theRulesOfTheRoomAndThePin() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(A)
            rig.open.single().send("@slow=5;emote-only=1;room-id=1 :tmi.twitch.tv ROOMSTATE #a")
            rig.wait()
            assertEquals(ChatRules(slowSeconds = 5, emotesOnly = true), rig.state.rules)
            assertEquals(emptyList(), rig.state.notices)
        }

    @Test
    fun messagesWaitForThePictureAndNotForTheNextChannel() =
        runTest {
            val rig = ChatRig(this)
            val picture = MutableStateFlow<PictureReport>(PictureReport.Shown(EPOCH - 8.seconds, Motion.LOADING))
            rig.pictures[A] = picture
            rig.look()
            rig.openStream(A)
            rig.open.single().say(1)
            rig.wait(30.seconds)
            assertEquals(emptyList(), rig.ids)
            picture.value = PictureReport.Shown(EPOCH, Motion.MOVING)
            rig.wait(1.seconds)
            assertEquals(listOf("streamer_a-1"), rig.ids)

            picture.value = PictureReport.Shown(EPOCH, Motion.LOADING)
            rig.open.single().say(2, at = EPOCH + 30.seconds)
            rig.wait(1.seconds)
            rig.openStream(B)
            rig.open.single().say(1)
            picture.value = PictureReport.Shown(EPOCH + 60.seconds, Motion.MOVING)
            rig.wait(10.seconds)
            assertEquals(listOf("streamer_b-1"), rig.ids)
            assertTrue(rig.seen.none { state -> state.rows.any { it.id == "streamer_a-2" } })
        }

    @Test
    fun saysHowTheEmotesStandAndReloadsThem() =
        runTest {
            val rig = ChatRig(this)
            rig.feed.reloadEmotes()
            rig.look()
            rig.openStream(A)
            rig.wait(1.seconds)
            assertEquals(
                listOf(
                    EmoteProvider.SEVENTV to false,
                    EmoteProvider.SEVENTV to true,
                    EmoteProvider.BTTV to false,
                    EmoteProvider.BTTV to true,
                    EmoteProvider.FFZ to false,
                    EmoteProvider.FFZ to true,
                    EmoteProvider.TWITCH to true,
                ),
                rig.state.emotes.sources
                    .map { it.provider to it.ofChannel },
            )
            assertTrue(
                rig.state.emotes.sources
                    .all { it.state == ChatEmoteState.None },
            )

            rig.emoteReply = { url -> if ("7tv.io/v3/users" in url) SEVEN_TV_USER else null }
            val asked = rig.emoteRequests.size
            rig.feed.reloadEmotes()
            rig.wait(1.seconds)
            assertEquals(asked + 6, rig.emoteRequests.size)
            assertEquals(
                1,
                rig.state.emotes.sources[1]
                    .state.shown,
            )

            rig.openStream(null)
            assertEquals(ChatEmotes(), rig.state.emotes)
        }

    @Test
    fun saysWhenSevenTvIsDown() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(A)
            rig.wait(1.seconds)
            assertNull(rig.state.emotes.sevenTvTrouble)
            repeat(4) { rig.sevenTv.failed(LurkError.Timeout) }
            rig.wait(1.seconds)
            assertEquals(ChatSevenTvTrouble(announced = false, message = null), rig.state.emotes.sevenTvTrouble)
            assertEquals(7, rig.state.emotes.sources.size)
        }

    @Test
    fun aKickChannelGetsItsSevenTvEmotes() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.kick.channel = {
                Outcome.Success(testChannel(Platform.KICK, it.login).copy(userId = "3000001"))
            }
            rig.openStream(KICK)
            assertTrue("https://7tv.io/v3/users/kick/3000001" in rig.emoteRequests)
            assertEquals(1, rig.updatesAsked)
        }

    /** Kick's answer didn't tell the number, so there is nobody to ask 7TV about. */
    @Test
    fun aKickChannelWithoutThatNumberStillHasChat() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(KICK)
            assertEquals(1, rig.open.size)
            assertEquals(listOf("https://7tv.io/v3/emote-sets/global"), rig.emoteRequests)
            assertEquals(0, rig.updatesAsked)
        }
}
