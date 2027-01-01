package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.chat.twitch.ircLine
import io.github.kemurixd.lurk.core.model.Platform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** What happens around a connection that is lost: what was missed comes back once and in order. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatSessionGapTest {
    @Test
    fun theGapDoesNotBringClearedMessagesBack() =
        runTest {
            val history = FakeHistory({ recentMessages() }, { recentMessages(privmsg(1), privmsg(2), privmsg(3)) })
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1), privmsg(2), ircLine(23))
            rig.flush()
            rig.reconnect()
            rig.transport.last.send(privmsg(4))
            rig.flush()

            assertEquals(listOf("system:cleared:1", "system:reconnecting:1", "m-3", "m-4"), rig.ids)
        }

    @Test
    fun notConnectedWhileNotWanted() =
        runTest {
            val history = FakeHistory({ recentMessages(privmsg(1)) }, { recentMessages(privmsg(2), privmsg(3)) })
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(2))
            runCurrent()

            rig.wanted.value = false
            runCurrent()
            assertTrue(rig.transport.last.closed)
            assertEquals(listOf("m-1", "m-2"), rig.ids, "what had arrived is kept")
            advanceTimeBy(10 * 60 * 1000L)
            runCurrent()
            assertEquals(1, rig.transport.connections.size)

            rig.wanted.value = true
            runCurrent()
            assertEquals(2, rig.transport.connections.size)
            rig.transport.last.send(privmsg(4))
            rig.flush()
            assertEquals(listOf("m-1", "m-2", "m-3", "m-4"), rig.ids, "the gap is filled and no line says so")
            assertEquals(ConnectionState.CONNECTED, rig.state.connection)
        }

    @Test
    fun wantedAgainDoesNotWaitForTheNextTry() =
        runTest {
            val rig = Rig(this)
            rig.transport.failure = { IllegalStateException("connection refused") }
            rig.start()
            advanceTimeBy(40.seconds)
            runCurrent()
            rig.wanted.value = false
            runCurrent()
            val before = rig.transport.connections.size
            rig.transport.failure = null
            rig.wanted.value = true
            runCurrent()
            assertEquals(before + 1, rig.transport.connections.size)
        }

    @Test
    fun backfillDedupes() =
        runTest {
            val history =
                FakeHistory(
                    { recentMessages(privmsg(0)) },
                    // Three messages already seen and two new ones, out of order. m-9 was never seen, but it is
                    // older than the last live message, so it is not part of the gap.
                    {
                        recentMessages(
                            privmsg(1),
                            privmsg(2),
                            privmsg(9, sentAtMs = TS_BASE_MS + 2500),
                            privmsg(5),
                            privmsg(3),
                            privmsg(4),
                        )
                    },
                )
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1), privmsg(2), privmsg(3))
            rig.flush()

            rig.reconnect()
            assertEquals(1, history.calls, "asked once the new connection is there, or something could slip through")
            rig.transport.last.send(privmsg(6))
            rig.flush()

            assertEquals(
                listOf("m-0", "m-1", "m-2", "m-3", "system:reconnecting:1", "m-4", "m-5", "m-6"),
                rig.ids,
            )
            assertEquals(ConnectionState.CONNECTED, rig.state.connection)
        }

    @Test
    fun kickFillsTheGapToo() =
        runTest {
            val recorded = fixture("kick/history.json")
            val history = FakeHistory({ "{}" }, { recorded })
            val rig = Rig(this, platform = Platform.KICK, history = history).start()
            rig.greet()
            assertEquals(emptyList(), rig.ids)
            rig.reconnect()
            rig.transport.last.send("{}")
            rig.flush()
            assertEquals(2, history.calls)
            assertEquals(6, rig.ids.size, "the line that says it and the five of the history")
        }

    @Test
    fun whatArrivesWhileTheGapIsFilledComesAfterIt() =
        runTest {
            val history =
                FakeHistory(
                    { recentMessages() },
                    {
                        delay(3.seconds)
                        recentMessages(privmsg(1), privmsg(2), privmsg(3))
                    },
                )
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1))
            rig.flush()
            rig.reconnect()
            // m-3 comes both ways, and m-2 is deleted before it is known.
            rig.transport.last.send(privmsg(3), clearMsg("m-2"), privmsg(4))
            rig.flush()
            assertEquals(ConnectionState.CONNECTED, rig.state.connection)
            assertEquals(listOf("m-1", "system:reconnecting:1"), rig.ids)
            advanceTimeBy(2.seconds)
            runCurrent()
            assertEquals(listOf("m-1", "system:reconnecting:1", "m-2", "m-3", "m-4"), rig.ids)
            assertEquals(
                listOf("m-2"),
                rig.state.items
                    .filter { it.deleted }
                    .map { it.message.id },
            )
        }

    @Test
    fun aGapThatCannotBeFilledHoldsNothingUpForLong() =
        runTest {
            val history =
                FakeHistory(
                    { recentMessages() },
                    { awaitCancellation() },
                )
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1))
            rig.flush()
            rig.reconnect()
            rig.transport.last.send(privmsg(2))
            advanceTimeBy(10.seconds)
            runCurrent()
            assertEquals(listOf("m-1", "system:reconnecting:1", "m-2"), rig.ids)
        }

    @Test
    fun aDropWhileTheGapIsFilledLosesNothing() =
        runTest {
            val history =
                FakeHistory(
                    { recentMessages() },
                    { awaitCancellation() },
                    { recentMessages(privmsg(1), privmsg(2), privmsg(3), privmsg(4)) },
                )
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1))
            rig.flush()
            rig.reconnect()
            rig.transport.last.send(privmsg(3))
            rig.flush()
            rig.reconnect()
            rig.transport.last.send(privmsg(5))
            rig.flush()
            assertEquals(3, history.calls)
            assertEquals(
                setOf("m-1", "m-2", "m-3", "m-4", "m-5"),
                rig.ids.filter { it.startsWith("m-") }.toSet(),
            )
            assertEquals(5, rig.ids.count { it.startsWith("m-") })
        }

    @Test
    fun aDropWhileTheFirstHistoryLoadsLosesNothing() =
        runTest {
            val history =
                FakeHistory(
                    { awaitCancellation() },
                    { recentMessages(privmsg(1), privmsg(2), privmsg(3), privmsg(4)) },
                )
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(3))
            rig.flush()
            assertEquals(emptyList(), rig.ids)
            rig.reconnect()
            rig.transport.last.send(privmsg(5))
            rig.flush()
            assertEquals(2, history.calls)
            assertEquals(
                listOf("m-1", "m-2", "m-3", "m-4", "m-5"),
                rig.ids.filter { it.startsWith("m-") }.sorted(),
            )
        }

    @Test
    fun aClearInTheGapEmptiesTheScreenToo() =
        runTest {
            val history =
                FakeHistory(
                    { recentMessages() },
                    { recentMessages(privmsg(1), privmsg(2), privmsg(3), clearMsg("m-1"), ircLine(23), privmsg(4)) },
                )
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1), privmsg(2))
            rig.flush()
            rig.reconnect()
            rig.transport.last.send(privmsg(5))
            rig.flush()
            assertEquals(listOf("system:cleared:1", "m-4", "m-5"), rig.ids)
        }

    @Test
    fun aClearFromBeforeTheGapClearsNothingAgain() =
        runTest {
            val lines = arrayOf(privmsg(1), ircLine(23), privmsg(2), privmsg(3))
            val history = FakeHistory({ recentMessages() }, { recentMessages(*lines) })
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1), ircLine(23), privmsg(2))
            rig.flush()
            rig.reconnect()
            rig.transport.last.send(privmsg(4))
            rig.flush()
            assertEquals(listOf("system:cleared:1", "m-2", "system:reconnecting:1", "m-3", "m-4"), rig.ids)
        }

    /** The first one was seen, the second one wasn't. */
    @Test
    fun aSecondClearInTheGapCounts() =
        runTest {
            val lines = arrayOf(privmsg(1), ircLine(23), privmsg(2), ircLine(23), privmsg(3))
            val history = FakeHistory({ recentMessages() }, { recentMessages(*lines) })
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1), ircLine(23))
            rig.flush()
            rig.reconnect()
            rig.transport.last.send(privmsg(4))
            rig.flush()
            assertEquals(listOf("system:cleared:2", "m-3", "m-4"), rig.ids)
        }

    /** The history tells what was deleted meanwhile, and those messages were never on screen. */
    @Test
    fun whatWasDeletedInTheGapStaysAway() =
        runTest {
            val history =
                FakeHistory(
                    { recentMessages() },
                    {
                        recentMessages(
                            privmsg(1),
                            privmsg(2, login = "user_b"),
                            privmsg(3),
                            clearMsg("m-3"),
                            clearMsg("m-1"),
                            "@room-id=$ROOM_ID;target-user-id=uid-user_b;tmi-sent-ts=$TS_BASE_MS " +
                                ":tmi.twitch.tv CLEARCHAT #$CHANNEL_LOGIN :user_b",
                            privmsg(4, login = "user_b"),
                        )
                    },
                )
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1))
            rig.flush()
            rig.reconnect()
            rig.transport.last.send(privmsg(5))
            rig.flush()
            assertEquals(
                listOf("m-1" to true, "system:reconnecting:1" to false, "m-4" to false, "m-5" to false),
                rig.state.items.map { it.message.id to it.deleted },
            )
        }

    @Test
    fun theNetworkBackIsReasonEnoughToTry() =
        runTest {
            val rig = Rig(this)
            rig.transport.failure = { IllegalStateException("connection refused") }
            rig.network.isOnline.value = false
            rig.start()
            advanceTimeBy(60.seconds)
            runCurrent()
            val before = rig.transport.connections.size
            rig.transport.failure = null
            rig.network.isOnline.value = true
            runCurrent()
            assertEquals(before + 1, rig.transport.connections.size)
            assertEquals(currentTime, rig.transport.last.openedAt)
        }

    @Test
    fun aConnectionFromBeforeTheNetworkWentIsReplaced() =
        runTest {
            val history = FakeHistory({ recentMessages() }, { recentMessages(privmsg(1), privmsg(2)) })
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1))
            rig.flush()
            rig.network.isOnline.value = false
            runCurrent()
            advanceTimeBy(5.seconds)
            rig.network.isOnline.value = true
            runCurrent()
            assertEquals(2, rig.transport.connections.size)
            assertTrue(
                rig.transport.connections
                    .first()
                    .closed,
            )
            rig.transport.last.send(privmsg(3))
            rig.flush()
            assertEquals(listOf("m-1", "m-2", "m-3"), rig.ids)
        }

    /** The report was wrong, or about another network: what still talks isn't dead. */
    @Test
    fun aConnectionThatSpeaksWithoutANetworkStays() =
        runTest {
            val rig = Rig(this).start()
            rig.network.isOnline.value = false
            runCurrent()
            rig.transport.last.send(privmsg(1))
            rig.flush()
            rig.network.isOnline.value = true
            rig.flush()
            assertEquals(1, rig.transport.connections.size)
        }

    @Test
    fun historyCancellationOnBackfillDoesNotKillChat() =
        runTest {
            val history = FakeHistory({ recentMessages() }, { throw CancellationException("timeout") })
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1))
            rig.flush()

            rig.reconnect()
            rig.transport.last.send(privmsg(2))
            rig.flush()
            assertEquals(2, history.calls)
            assertEquals(ConnectionState.CONNECTED, rig.state.connection)
            assertEquals(listOf("m-1", "system:reconnecting:1", "m-2"), rig.ids)
        }

    @Test
    fun backfillKeepsSameMillisecond() =
        runTest {
            val history =
                FakeHistory(
                    { recentMessages() },
                    // m-7 was missed and carries the same millisecond as m-3, the newest message shown.
                    { recentMessages(privmsg(3), privmsg(7, sentAtMs = TS_BASE_MS + 3000)) },
                )
            val rig = Rig(this, history = history).start()
            rig.transport.last.send(privmsg(1), privmsg(2), privmsg(3))
            rig.flush()

            rig.reconnect()
            rig.transport.last.send(privmsg(8))
            rig.flush()

            assertEquals(listOf("m-1", "m-2", "m-3", "system:reconnecting:1", "m-7", "m-8"), rig.ids)
        }
}
