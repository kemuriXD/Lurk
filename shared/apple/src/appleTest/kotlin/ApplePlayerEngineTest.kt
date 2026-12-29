package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.player.EngineError
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.MediaInfo
import io.github.kemurixd.lurk.feature.player.StartOptions
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.LiveTuning
import io.github.kemurixd.lurk.playback.ResolvedStream
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val KICK_CHANNEL = ChannelRef(Platform.KICK, "somechannel")

@Suppress("MagicNumber", "TooManyFunctions")
@OptIn(ExperimentalCoroutinesApi::class)
class ApplePlayerEngineTest {
    private val player = FakeApplePlayer()

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private class Rig(
        test: TestScope,
        reply: Reply,
    ) {
        val core = test.testCore(reply = reply)
        var now = Instant.fromEpochSeconds(1_700_000_000)
        private val clock =
            object : Clock {
                override fun now() = this@Rig.now
            }
        val engine = ApplePlayerEngine(TestDispatchers(StandardTestDispatcher(test.testScheduler)), clock)

        suspend fun stream(): ResolvedStream = core.resolved(KICK_CHANNEL)
    }

    /** An engine of its own beside a core that only resolves streams for it. */
    private fun engineTest(
        reply: Reply = kickIsLive,
        block: suspend TestScope.(Rig) -> Unit,
    ) = runTest {
        val rig = Rig(this, reply)
        block(rig)
        rig.core.close()
    }

    /** One with [player] attached and a stream loaded. */
    private fun loadedTest(
        play: Boolean = true,
        reply: Reply = kickIsLive,
        block: suspend TestScope.(engine: ApplePlayerEngine, rig: Rig) -> Unit,
    ) = engineTest(reply) { rig ->
        rig.engine.attach(player)
        rig.engine.prepare(rig.stream(), options(play))
        player.calls.clear()
        block(rig.engine, rig)
    }

    private fun options(
        play: Boolean = true,
        target: Duration? = null,
    ) = StartOptions(
        variant = null,
        audioOnly = false,
        speed = 1f,
        tuning = tuning(target),
        profile = BufferProfile.entries.first(),
        media = MediaInfo("", "", null),
        play = play,
    )

    private fun tuning(target: Duration?) = LiveTuning(target, null, null, 1f, 1f)

    private val FakeApplePlayer.id get() = loads.last().id

    @Test
    fun itBuffersAsSoonAsPrepareReturns() =
        engineTest { rig ->
            assertEquals(EngineState.Idle, rig.engine.state.value)
            rig.engine.attach(player)

            rig.engine.prepare(rig.stream(), options())

            assertEquals(EngineState.Buffering, rig.engine.state.value)
            val load = player.loads.single()
            assertEquals("lurkhls://" + KICK_MASTER_URL.removePrefix("https://"), load.address)
            assertTrue(load.play)
        }

    @Test
    fun aPausedStartIsPausedEvenWhileItLoads() =
        loadedTest(play = false) { engine, _ ->
            assertEquals(EngineState.Paused, engine.state.value)
            assertFalse(player.loads.single().play)

            engine.onState(player.id, ApplePlayerState.BUFFERING)

            assertEquals(EngineState.Paused, engine.state.value)
        }

    @Test
    fun aReportIsSeenAtOnce() =
        loadedTest { engine, _ ->
            val reports =
                listOf(
                    ApplePlayerState.PLAYING to EngineState.Playing,
                    ApplePlayerState.BUFFERING to EngineState.Buffering,
                    ApplePlayerState.PAUSED to EngineState.Paused,
                )
            for ((report, state) in reports) {
                engine.onState(player.id, report)
                assertEquals(state, engine.state.value)
            }
        }

    /** AVPlayer pauses itself after it, and that is no pause. */
    @Test
    fun anEndOrAFailureStays() =
        engineTest { rig ->
            rig.engine.attach(player)
            val ends =
                listOf(
                    ApplePlayerState.ENDED to EngineState.Ended,
                    ApplePlayerState.NETWORK_FAILED to EngineState.Failed(EngineError.Network),
                    ApplePlayerState.STREAM_FAILED to EngineState.Failed(EngineError.Source),
                )
            for ((report, state) in ends) {
                rig.engine.prepare(rig.stream(), options())
                rig.engine.onState(player.id, report)
                rig.engine.onState(player.id, ApplePlayerState.PAUSED)
                assertEquals(state, rig.engine.state.value)
            }
        }

    @Test
    fun aPauseCountsAtOnceAndAlsoWhileItLoads() =
        loadedTest { engine, _ ->
            engine.pause()
            assertEquals(EngineState.Paused, engine.state.value)
            engine.onState(player.id, ApplePlayerState.BUFFERING)
            assertEquals(EngineState.Paused, engine.state.value)

            engine.play()
            assertEquals(EngineState.Buffering, engine.state.value)
            assertEquals(listOf("pause", "play"), player.calls)
        }

    @Test
    fun aPauseByTheSystemIsAPause() =
        loadedTest { engine, _ ->
            engine.onState(player.id, ApplePlayerState.PLAYING)
            engine.onState(player.id, ApplePlayerState.PAUSED)
            engine.onState(player.id, ApplePlayerState.BUFFERING)
            assertEquals(EngineState.Paused, engine.state.value)

            // The play button on the lock screen.
            engine.onState(player.id, ApplePlayerState.PLAYING)
            engine.onState(player.id, ApplePlayerState.BUFFERING)
            assertEquals(EngineState.Buffering, engine.state.value)
        }

    @Test
    fun aPlayerMayReportFromInsideACall() =
        engineTest { rig ->
            player.onCall = { call ->
                when (call) {
                    "load", "play" -> rig.engine.onState(player.id, ApplePlayerState.PLAYING)
                    "pause" -> rig.engine.onState(player.id, ApplePlayerState.PAUSED)
                }
            }
            rig.engine.attach(player)

            rig.engine.prepare(rig.stream(), options())
            assertEquals(EngineState.Playing, rig.engine.state.value)
            rig.engine.pause()
            assertEquals(EngineState.Paused, rig.engine.state.value)
            rig.engine.play()
            assertEquals(EngineState.Playing, rig.engine.state.value)
        }

    @Test
    fun anOlderLoadChangesNothing() =
        loadedTest { engine, rig ->
            val old = player.id
            engine.prepare(rig.stream(), options())
            assertNotEquals(old, player.id)
            val stalls = mutableListOf<Unit>()
            val heads = mutableListOf<Instant>()
            backgroundScope.launch { engine.stalls.collect { stalls += it } }
            backgroundScope.launch { engine.playhead.collect { heads += it } }
            runCurrent()

            engine.onState(old, ApplePlayerState.ENDED)
            engine.onStall(old)
            engine.onPlayhead(old, 1_000)
            engine.onDelay(old, 8.0)
            runCurrent()

            assertEquals(EngineState.Buffering, engine.state.value)
            assertTrue(stalls.isEmpty())
            assertTrue(heads.isEmpty())
            assertNull(engine.stats.value)
            assertNull(engine.playlist(old, player.loads.first().address), "its stream was replaced")
        }

    @Test
    fun aCancelledPrepareNeverLoads() =
        engineTest { rig ->
            rig.engine.attach(player)
            val stream = rig.stream()
            val prepare =
                launch {
                    coroutineContext[kotlinx.coroutines.Job]?.cancel()
                    rig.engine.prepare(stream, options())
                }
            prepare.join()

            assertTrue(player.loads.isEmpty())
            assertEquals(EngineState.Idle, rig.engine.state.value)
        }

    @Test
    fun stopUnloadsOnceAndIsIdle() =
        loadedTest { engine, _ ->
            val id = player.id
            engine.onDelay(id, 8.0)
            engine.stop()
            engine.stop()
            engine.onState(id, ApplePlayerState.PLAYING)
            engine.play()

            assertEquals(EngineState.Idle, engine.state.value)
            assertNull(engine.stats.value)
            assertEquals(listOf("unload"), player.calls)
        }

    @Test
    fun aStreamWaitsForThePlayer() =
        engineTest { rig ->
            rig.engine.prepare(rig.stream(), options(target = 5.seconds))
            assertEquals(EngineState.Buffering, rig.engine.state.value)
            rig.engine.pause()
            rig.engine.setLiveTuning(tuning(9.seconds))

            rig.engine.attach(player)

            assertEquals(listOf("load"), player.calls)
            assertFalse(player.loads.single().play)
            assertEquals(9.0, player.loads.single().behindLive)
            assertEquals(EngineState.Paused, rig.engine.state.value)
            rig.engine.attach(player)
            assertEquals(listOf("load"), player.calls, "it has the stream already")
        }

    @Test
    fun aStreamStoppedBeforeThereIsAPlayerIsNotLoaded() =
        engineTest { rig ->
            rig.engine.prepare(rig.stream(), options())
            rig.engine.stop()
            rig.engine.attach(player)

            assertTrue(player.calls.isEmpty())
        }

    @Test
    fun anotherPlayerTakesTheStreamOver() =
        loadedTest { engine, _ ->
            val old = player.id
            engine.onState(old, ApplePlayerState.PLAYING)
            val second = FakeApplePlayer()

            engine.attach(second)

            assertEquals(listOf("unload"), player.calls)
            assertTrue(second.loads.single().play)
            assertEquals(EngineState.Buffering, engine.state.value)
            engine.onState(old, ApplePlayerState.PAUSED)
            assertEquals(EngineState.Buffering, engine.state.value)
        }

    @Test
    fun playlistsComeThroughTheSession() =
        loadedTest { engine, _ ->
            val load = player.loads.single()

            val master = assertNotNull(engine.playlist(load.id, load.address))
            val media = master.lines().single { it.startsWith("lurkhls://") }
            assertEquals("lurkhls://" + KICK_MEDIA_URL.removePrefix("https://"), media)
            val pieces = assertNotNull(engine.playlist(load.id, media))

            assertTrue("#EXT-X-TARGETDURATION:2\n" in pieces)
            assertFalse("PREFETCH" in pieces)
            assertEquals(2.seconds, engine.stats.value?.segment)
            assertNull(engine.stats.value?.latency)
        }

    @Test
    fun aPlaylistThatFailsOrIsNotOursIsNull() =
        loadedTest(reply = { request ->
            if (request.url.toString() == KICK_MEDIA_URL) {
                respond("", HttpStatusCode.NotFound)
            } else {
                kickIsLive(request)
            }
        }) { engine, _ ->
            val id = player.id

            assertNull(engine.playlist(id, playerAddress(KICK_MEDIA_URL)))
            assertNull(engine.playlist(id, KICK_MASTER_URL), "only addresses it was given")
            assertNull(engine.playlist(id + 1, player.loads.single().address))
        }

    /** A renewed grant: what plays goes on until the new load is ready, and needs its playlists for that. */
    @Test
    fun theLoadBeforeStillGetsItsPlaylistsWithinOneSession() =
        engineTest { rig ->
            rig.engine.attach(player)
            val stream = rig.stream()
            rig.engine.prepare(stream, options())
            val old = player.id
            rig.engine.prepare(stream.copy(masterUrl = "$KICK_MASTER_URL&new=1"), options())

            assertNotNull(rig.engine.playlist(old, playerAddress(KICK_MEDIA_URL)))
            rig.engine.stop()
            assertNull(rig.engine.playlist(old, playerAddress(KICK_MEDIA_URL)))
        }

    @Test
    fun aPlaylistForAReplacedStreamLeavesTheNewOneAlone() {
        var hold = true
        loadedTest(reply = { request ->
            if (request.url.toString() == KICK_MEDIA_URL && hold) awaitCancellation()
            kickIsLive(request)
        }) { engine, rig ->
            val asked = launch { engine.playlist(player.id, playerAddress(KICK_MEDIA_URL)) }
            runCurrent()
            hold = false
            engine.prepare(rig.stream(), options())
            asked.cancel()
            runCurrent()

            assertNull(engine.stats.value)
        }
    }

    @Test
    fun theDelayIsKnownOnlyWhilePlaying() =
        loadedTest { engine, _ ->
            val id = player.id
            engine.onDelay(id, 8.5)
            assertEquals(8.5.seconds, engine.stats.value?.latency)
            engine.onDelay(id, Double.NaN)
            assertEquals(8.5.seconds, engine.stats.value?.latency)

            // Paused, it falls behind without a word from the player.
            engine.pause()
            assertNull(engine.stats.value?.latency)
            engine.onDelay(id, 8.5)
            assertNull(engine.stats.value?.latency)

            engine.play()
            engine.onDelay(id, 9.0)
            assertEquals(9.seconds, engine.stats.value?.latency)
            engine.onState(id, ApplePlayerState.PAUSED)
            assertNull(engine.stats.value?.latency)
        }

    @Test
    fun aJumpToLiveForgetsTheOldDelay() =
        loadedTest { engine, _ ->
            engine.onDelay(player.id, 60.0)
            engine.seekToLive()

            assertEquals(listOf("seekToLive"), player.calls)
            assertNull(engine.stats.value?.latency)
        }

    @Test
    fun stallsAndThePlayheadAreHandedOn() =
        loadedTest { engine, _ ->
            var stalls = 0
            val heads = mutableListOf<Instant>()
            backgroundScope.launch { engine.stalls.collect { stalls++ } }
            backgroundScope.launch { engine.playhead.collect { heads += it } }
            runCurrent()

            engine.onStall(player.id)
            engine.onPlayhead(player.id, 1_700_000_000_000)
            runCurrent()

            assertEquals(1, stalls)
            assertEquals(listOf(Instant.fromEpochMilliseconds(1_700_000_000_000)), heads)
        }

    /** Nearer than three pieces AVPlayer doesn't go, and its own choice was measured to run without a stall. */
    @Test
    fun aTargetIsOnlyGivenWhenItIsFurtherBackThanTheDefault() =
        loadedTest { engine, _ ->
            assertNull(player.loads.single().behindLive)

            engine.setLiveTuning(tuning(5.seconds))
            engine.setLiveTuning(tuning(6.seconds))
            assertTrue(player.calls.isEmpty())
            engine.setLiveTuning(tuning(7.seconds))
            engine.setLiveTuning(tuning(7.seconds))
            engine.setLiveTuning(tuning(null))

            assertEquals(listOf("setBehindLive 7.0", "setBehindLive null"), player.calls)
        }

    @Test
    fun itSettlesFurtherBackThanAsked() =
        engineTest { rig ->
            assertEquals(10.seconds, rig.engine.nearestToLive(5.seconds, 2.seconds))
            assertEquals(13.seconds, rig.engine.nearestToLive(9.seconds, 2.seconds))
        }

    /** Where the newest piece ends in the playlists of [datedTest]; null for one without dates. */
    private var end: Instant? = null

    private fun datedTest(block: suspend TestScope.(engine: ApplePlayerEngine, rig: Rig) -> Unit) =
        loadedTest(reply = { request ->
            end?.takeIf { request.url.toString() == KICK_MEDIA_URL }?.let { respondPieces(it) } ?: kickIsLive(request)
        }, block = block)

    /** A playlist comes whose newest piece ended [age] ago by the device's clock. */
    private suspend fun Rig.playlist(age: Duration) {
        end = now - age
        assertNotNull(engine.playlist(player.id, playerAddress(KICK_MEDIA_URL)))
    }

    private fun Rig.nearest() = engine.nearestToLive(5.seconds, 2.seconds)

    /** Kick dates the last of these pieces a second too early, 2 s after [start] in place of 3. */
    private fun misdatedTest(
        start: Instant,
        block: suspend TestScope.(engine: ApplePlayerEngine, rig: Rig) -> Unit,
    ) = loadedTest(reply = { request ->
        if (request.url.toString() == KICK_MEDIA_URL) {
            respond(
                "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:500\n" +
                    "#EXT-X-PROGRAM-DATE-TIME:$start\n#EXTINF:3.000,live\nhttps://pieces.example/500.ts\n" +
                    "#EXT-X-PROGRAM-DATE-TIME:${start + 2.seconds}\n#EXTINF:2.000,live\n" +
                    "https://pieces.example/501.ts\n",
            )
        } else {
            kickIsLive(request)
        }
    }, block = block)

    private suspend fun ApplePlayerEngine.dates(): List<Instant> {
        val text = assertNotNull(playlist(player.id, playerAddress(KICK_MEDIA_URL)))
        return text.lines().filter { "DATE-TIME:" in it }.map { Instant.parse(it.substringAfter("DATE-TIME:")) }
    }

    @Test
    fun kicksDatesAreCorrectedForThePictureAndForLive() {
        val start = Instant.fromEpochSeconds(1_700_000_000)
        misdatedTest(start) { engine, rig ->
            rig.now = start + 15.seconds

            assertEquals(listOf(start, start + 3.seconds), engine.dates())
            // The newest piece ended 10 s ago, not 11.
            assertEquals(19.seconds, rig.nearest())

            engine.prepare(rig.stream(), options())
            assertEquals(listOf(start, start + 3.seconds), engine.dates(), "in the next stream too")
        }
    }

    /** What is known about Twitch's ads has the dates of its playlists, so those have to stay. */
    @Test
    fun twitchsDatesStayAsTheyAre() {
        val start = Instant.fromEpochSeconds(1_700_000_000)
        misdatedTest(start) { engine, rig ->
            engine.prepare(rig.stream().copy(channel = ChannelRef(Platform.TWITCH, "somechannel")), options())

            assertEquals(listOf(start, start + 2.seconds), engine.dates())
        }
    }

    /** Dates that are a minute old are no reason to be behind: that is as near as the stream can be played. */
    @Test
    fun datesThatAreLateCountAsNearToLive() =
        datedTest { _, rig ->
            rig.playlist(age = 60.seconds)

            assertEquals(69.seconds, rig.nearest())
            assertEquals(76.seconds, rig.engine.nearestToLive(13.seconds, 2.seconds))
        }

    @Test
    fun aHealthyStreamIsAsNearAsWithoutDates() =
        datedTest { _, rig ->
            assertNotNull(rig.engine.playlist(player.id, playerAddress(KICK_MEDIA_URL)))
            assertEquals(10.seconds, rig.nearest())

            // The last is an ad that is dated ahead, or a clock that is slow.
            for (age in listOf(0.5.seconds, 1.seconds, (-30).seconds)) {
                rig.playlist(age)
                assertEquals(10.seconds, rig.nearest())
            }
        }

    /** The age of a stream that stands still grows with every look at it, and the picture really falls behind then. */
    @Test
    fun aPlaylistThatGetsNoPiecesChangesNothing() =
        datedTest { _, rig ->
            rig.playlist(age = 2.seconds)
            repeat(10) {
                rig.now += 2.seconds
                assertNotNull(rig.engine.playlist(player.id, playerAddress(KICK_MEDIA_URL)))
            }

            assertEquals(11.seconds, rig.nearest())
        }

    /** The picture has the old dates until it comes to the new pieces, three pieces and a load later. */
    @Test
    fun datesThatGetRightAgainCountOnceTheyAreOnScreen() =
        datedTest { _, rig ->
            rig.playlist(age = 60.seconds)
            repeat(5) {
                rig.now += 2.seconds
                rig.playlist(age = 1.seconds)
                assertEquals(69.seconds, rig.nearest())
            }
            rig.now += 2.seconds
            rig.playlist(age = 1.seconds)
            assertEquals(10.seconds, rig.nearest())

            rig.now += 2.seconds
            rig.playlist(age = 60.seconds)
            assertEquals(69.seconds, rig.nearest())
        }

    @Test
    fun onlyTheSameSessionKeepsWhatWasMeasured() =
        datedTest { engine, rig ->
            val stream = rig.stream()
            engine.prepare(stream, options())
            rig.playlist(age = 60.seconds)

            engine.prepare(stream.copy(masterUrl = "$KICK_MASTER_URL&new=1"), options())
            assertEquals(69.seconds, rig.nearest())
            engine.prepare(rig.stream(), options())
            assertEquals(10.seconds, rig.nearest())
        }

    @Test
    fun choicesItCannotFollowAreHarmless() =
        loadedTest { engine, _ ->
            engine.setVariant(null)
            engine.setSpeed(2f)
            engine.setAudioOnly(true)

            assertTrue(player.calls.isEmpty())
            assertEquals(EngineState.Buffering, engine.state.value)
        }

    @Test
    fun ordersWithoutAStreamDoNothing() =
        engineTest { rig ->
            rig.engine.attach(player)
            rig.engine.play()
            rig.engine.pause()
            rig.engine.seekToLive()
            rig.engine.setLiveTuning(tuning(9.seconds))
            rig.engine.stop()

            assertTrue(player.calls.isEmpty())
            assertEquals(EngineState.Idle, rig.engine.state.value)
        }

    @Test
    fun closeUnloadsOnceAndTakesNothingMore() =
        loadedTest { engine, rig ->
            val load = player.loads.single()
            val stream = rig.stream()
            engine.close()
            engine.close()
            engine.stop()
            engine.prepare(stream, options())
            engine.onState(load.id, ApplePlayerState.PLAYING)
            val late = FakeApplePlayer()
            engine.attach(late)

            assertEquals(listOf("unload"), player.calls)
            assertTrue(late.calls.isEmpty())
            assertEquals(EngineState.Idle, engine.state.value)
            assertNull(engine.playlist(load.id, load.address))
        }

    @Test
    fun noTextHoldsAnAddress() =
        loadedTest { engine, _ ->
            engine.onState(player.id, ApplePlayerState.NETWORK_FAILED)

            for (text in listOf(engine.toString(), engine.state.value.toString(), engine.stats.value.toString())) {
                assertFalse("playback.example" in text || "secret" in text, text)
            }
        }
}
