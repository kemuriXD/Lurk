package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.HiddenPerson
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.testing.testChannel
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val OK = HttpStatusCode.OK

class PersonCardTest {
    private fun TestScope.watching(
        stream: ChannelRef = A,
        messages: Int = 2,
    ): ChatRig {
        val rig = ChatRig(this)
        rig.twitch.channel = { Outcome.Success(person(it)) }
        rig.kick.channel = { Outcome.Success(person(it)) }
        rig.look()
        rig.openStream(stream)
        repeat(messages) { rig.open.single().say(it + 1, at = EPOCH + it.minutes) }
        rig.wait()
        return rig
    }

    private fun person(ref: ChannelRef) =
        testChannel(
            ref.platform,
            login = ref.login,
        ).copy(id = "1", userId = "500", avatarUrl = "https://p/${ref.login}")

    private fun Line.other(n: Int) =
        send(
            "@display-name=User_B;id=$login-b$n;room-id=1;tmi-sent-ts=${EPOCH.toEpochMilliseconds()};user-id=u2 " +
                ":user_b!user_b@user_b.tmi.twitch.tv PRIVMSG #$login :from b",
        )

    private fun ChatRig.openCard(): ChatAuthor {
        val author = assertNotNull(state.rows.first().author)
        card.open(author)
        wait()
        return author
    }

    private val ChatRig.person get() = assertNotNull(card.state.value)
    private val ChatRig.past get() = assertNotNull(person.history)
    private val ChatHistory.ids get() = days.flatMap { it.rows }.map { it.id }

    private fun kept(
        id: String,
        at: Instant,
        text: String = "text $id",
        room: String = "1",
        user: String = "u1",
    ) = """{"raw":"@id=$id;room-id=$room;user-id=$user;display-name=User_A;tmi-sent-ts=${at.toEpochMilliseconds()} """ +
        """:user_a!user_a@user_a.tmi.twitch.tv PRIVMSG #a :$text","type":1}"""

    private fun page(vararg messages: String) = OK to messages.joinToString(",", """{"messages":[""", "]}")

    private val twoMonths =
        OK to """{"availableLogs":[{"year":"2026","month":"11"},{"year":"2026","month":"9"}]}"""

    private fun ChatRig.keepsTwoMonths() {
        archiveReply = { url ->
            when {
                "/list?" in url -> twoMonths
                "/2026/11?" in url -> page(kept("n2", EPOCH), kept("n1", EPOCH - 20.hours))
                else -> page(kept("s1", Instant.parse("2026-09-03T10:00:00Z"), "Old words"))
            }
        }
    }

    @Test
    fun theCardHasWhatTheyWroteSinceJoiningNewestFirst() =
        runTest {
            val rig = watching()
            rig.open.single().other(1)
            rig.wait()
            val author = rig.openCard()
            assertEquals(author, rig.person.author)
            assertEquals(ChannelRef(Platform.TWITCH, "user_a"), rig.person.channel)
            assertEquals("https://p/user_a", rig.person.pictureUrl)
            assertEquals(listOf("streamer_a-2", "streamer_a-1"), rig.person.rows.map { it.id })
            assertSame(rig.state.rows[1], rig.person.rows[0])
            rig.open.single().say(3)
            rig.wait()
            assertEquals(3, rig.person.rows.size)
            assertEquals(emptyList(), rig.archiveRequests)
            rig.card.close()
            rig.wait()
            assertNull(rig.card.state.value)
        }

    @Test
    fun anotherStreamClosesIt() =
        runTest {
            val rig = watching()
            rig.openCard()
            rig.openStream(B)
            rig.wait()
            assertNull(rig.card.state.value)
        }

    @Test
    fun theirChannelOnKickCanHaveAnotherName() =
        runTest {
            val rig = watching(KICK, messages = 0)
            rig.card.open(ChatAuthor("7", "user_a", "User_A", ChatColor(0, 0), channelLogin = "user-a"))
            rig.wait()
            assertEquals(ChannelRef(Platform.KICK, "user-a"), rig.person.channel)
        }

    @Test
    fun whoIsHiddenIsGoneFromTheChatAndComesBack() =
        runTest {
            val rig = watching()
            rig.open.single().other(1)
            rig.wait()
            val author = rig.openCard()
            rig.card.hide(author)
            rig.wait()
            assertEquals(listOf("streamer_a-b1"), rig.ids)
            assertTrue(rig.person.hidden)
            assertEquals(2, rig.person.rows.size, "the card still has them")
            val hidden = HiddenPerson(Platform.TWITCH, "u1", "user_a")
            assertEquals(listOf(hidden), rig.choices.hiddenPeople.first())
            rig.card.hide(author)
            rig.choices.show(Platform.KICK, "u1")
            rig.wait()
            assertEquals(listOf(hidden), rig.choices.hiddenPeople.first())
            rig.choices.show(Platform.TWITCH, "u1")
            rig.wait()
            assertEquals(listOf("streamer_a-1", "streamer_a-2", "streamer_a-b1"), rig.ids)
            assertEquals(1, rig.lines.size)
        }

    @Test
    fun theSameNumberOnTheOtherServiceIsSomebodyElse() =
        runTest {
            val rig = watching()
            rig.choices.hide(HiddenPerson(Platform.KICK, "u1", "user_a"))
            rig.wait()
            assertEquals(2, rig.state.rows.size)
        }

    @Test
    fun fullHistoryComesAMonthAtATimeByDay() =
        runTest {
            val rig = watching()
            rig.keepsTwoMonths()
            rig.openCard()
            rig.card.openHistory()
            rig.wait()
            assertEquals(ChatHistoryState.READY, rig.past.state)
            assertEquals(listOf(listOf("n2"), listOf("n1")), rig.past.days.map { day -> day.rows.map { it.id } })
            assertEquals(Instant.parse("2026-11-07T00:00:00Z"), rig.past.days[0].start)
            assertEquals("https://lurkology.com/logs?c=streamer_a", rig.past.website)
            assertTrue(rig.past.hasMore)
            assertEquals(
                listOf(
                    "https://logs.ivr.fi/list?channelid=1&userid=u1",
                    "https://logs.ivr.fi/channelid/1/userid/u1/2026/11?json=1&reverse=1&limit=500&offset=0",
                ),
                rig.archiveRequests,
            )
            rig.card.loadMore()
            rig.card.loadMore()
            rig.wait()
            assertEquals(listOf("n2", "n1", "s1"), rig.past.ids)
            assertEquals(false, rig.past.hasMore)
            rig.card.loadMore()
            rig.wait()
            assertEquals(3, rig.archiveRequests.size)
        }

    @Test
    fun aFullAnswerIsFollowedByTheRestOfTheMonth() =
        runTest {
            val rig = watching()
            rig.archiveReply = { url ->
                when {
                    "/list?" in url -> OK to """{"availableLogs":[{"year":"2026","month":"11"}]}"""
                    "offset=0" in url -> page(*Array(500) { kept("x$it", EPOCH - it.minutes) })
                    else -> page(kept("x499", EPOCH - 499.minutes), kept("x500", EPOCH - 500.minutes))
                }
            }
            rig.openCard()
            rig.card.openHistory()
            rig.wait()
            rig.card.loadMore()
            rig.wait()
            assertEquals(501, rig.past.ids.size)
            assertTrue(rig.archiveRequests.last().endsWith("/2026/11?json=1&reverse=1&limit=500&offset=500"))
        }

    @Test
    fun anArchiveThatIgnoresTheOffsetIsNotAskedWithoutEnd() =
        runTest {
            val rig = watching()
            rig.archiveReply = { url ->
                when {
                    rig.archiveRequests.size > 30 -> HttpStatusCode.BadGateway to ""
                    "/list?" in url -> twoMonths
                    "/2026/11?" in url -> page(*Array(500) { kept("x$it", EPOCH - it.minutes) })
                    else -> page(kept("s1", Instant.parse("2026-09-03T10:00:00Z")))
                }
            }
            rig.openCard()
            rig.card.openHistory()
            rig.wait()
            assertEquals(2, rig.archiveRequests.size)
            rig.card.loadMore()
            rig.wait()
            assertEquals(4, rig.archiveRequests.size, "the same page once more, then the next month")
            assertEquals(501, rig.past.ids.size)
            assertEquals(false, rig.past.hasMore || rig.past.moreFailed)
        }

    @Test
    fun aLongRowOfEmptyMonthsIsAskedForAFewAtATime() =
        runTest {
            val rig = watching()
            val months = (1..10).joinToString(",") { """{"year":"2026","month":"$it"}""" }
            rig.archiveReply = { url ->
                when {
                    "/list?" in url -> OK to """{"availableLogs":[$months]}"""
                    "/2026/1?" in url -> page(kept("j1", Instant.parse("2026-01-03T10:00:00Z")))
                    else -> page()
                }
            }
            rig.openCard()
            rig.card.openHistory()
            rig.wait()
            assertEquals(1 + 4, rig.archiveRequests.size)
            assertEquals(ChatHistoryState.READY, rig.past.state, "there can still be something")
            assertEquals(emptyList(), rig.past.ids)
            assertTrue(rig.past.hasMore)
            rig.card.loadMore()
            rig.wait()
            assertEquals(1 + 8, rig.archiveRequests.size)
            assertTrue(rig.past.hasMore && !rig.past.loadingMore)
            rig.card.loadMore()
            rig.wait()
            assertEquals(1 + 10, rig.archiveRequests.size)
            assertEquals(listOf("j1"), rig.past.ids)
            assertEquals(false, rig.past.hasMore)
        }

    @Test
    fun onKickTheOtherArchiveIsAskedByThePersonBehindTheChannel() =
        runTest {
            val rig = watching(KICK, messages = 0)
            rig.archiveReply = { url ->
                if ("/list?" in url) {
                    twoMonths
                } else {
                    page(kept("k1", EPOCH, room = "500", user = "7"), kept("k2", EPOCH, room = "1", user = "7"))
                }
            }
            rig.card.open(ChatAuthor("7", "user_a", "User_A", ChatColor(0, 0)))
            rig.card.openHistory()
            rig.wait()
            assertEquals("https://logs.cyex.app/kick/list?channelid=500&userid=7", rig.archiveRequests.first())
            assertEquals(listOf("k1"), rig.past.ids, "the other one is from another channel")
            assertEquals("https://lurkology.com/logs?c=streamer_k&p=kick", rig.past.website)
        }

    @Test
    fun whoCameWithoutANumberIsLookedUpForTheArchive() =
        runTest {
            val rig = watching(KICK, messages = 0)
            rig.card.open(ChatAuthor("User_A", "user_a", "User_A", ChatColor(0, 0)))
            rig.card.openHistory()
            rig.wait()
            assertEquals("https://logs.cyex.app/kick/list?channelid=500&userid=500", rig.archiveRequests.single())
        }

    @Test
    fun nothingKeptAndAskedToBeLeftOutLookTheSame() =
        runTest {
            val rig = watching()
            rig.openCard()
            rig.card.openHistory()
            rig.wait()
            assertEquals(ChatHistoryState.NOTHING_KEPT, rig.past.state)
            rig.card.closeHistory()
            rig.wait()
            assertNull(rig.person.history)
            rig.archiveReply = { HttpStatusCode.Forbidden to "The requested user has opted out of being logged" }
            rig.card.openHistory()
            rig.wait()
            assertEquals(ChatHistoryState.NOTHING_KEPT, rig.past.state)
        }

    @Test
    fun anArchiveThatFailsCanBeAskedAgain() =
        runTest {
            val rig = watching()
            rig.openCard()
            rig.archiveReply = { HttpStatusCode.BadGateway to "" }
            rig.card.openHistory()
            rig.wait()
            assertEquals(ChatHistoryState.CANT_LOAD, rig.past.state)
            rig.keepsTwoMonths()
            rig.card.openHistory()
            rig.wait()
            assertEquals(ChatHistoryState.READY, rig.past.state)

            rig.archiveReply = { HttpStatusCode.BadGateway to "" }
            rig.card.loadMore()
            rig.wait()
            assertEquals(listOf("n2", "n1"), rig.past.ids, "what was there stays")
            assertTrue(rig.past.moreFailed && rig.past.hasMore)
            rig.keepsTwoMonths()
            rig.card.loadMore()
            rig.wait()
            assertEquals(3, rig.past.ids.size)
            assertEquals(false, rig.past.moreFailed)
        }

    @Test
    fun anAnswerThatMakesNoSenseIsAFailure() =
        runTest {
            val rig = watching()
            rig.openCard()
            rig.archiveReply = { OK to "<html>" }
            rig.card.openHistory()
            rig.wait()
            assertEquals(ChatHistoryState.CANT_LOAD, rig.past.state)
        }

    @Test
    fun searchLooksThroughWhatIsThere() =
        runTest {
            val rig = watching()
            rig.keepsTwoMonths()
            rig.openCard()
            rig.card.openHistory()
            rig.wait()
            rig.card.search("  old WORDS ")
            rig.wait()
            assertEquals(emptyList(), rig.past.ids)
            assertTrue(rig.past.hasMore)
            rig.card.loadMore()
            rig.wait()
            assertEquals(listOf("s1"), rig.past.ids)
            rig.card.search("")
            rig.wait()
            assertEquals(3, rig.past.ids.size)
        }

    @Test
    fun aSlowAnswerForAClosedHistoryChangesNothing() =
        runTest {
            val rig = watching()
            rig.openCard()
            rig.archiveReply = { awaitCancellation() }
            rig.card.openHistory()
            rig.wait()
            assertEquals(ChatHistoryState.LOADING, rig.past.state)
            val running = rig.running()
            rig.card.close()
            rig.wait()
            assertNull(rig.card.state.value)
            assertTrue(rig.running() < running)
        }
}
