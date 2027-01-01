package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.MediaInfo
import io.github.kemurixd.lurk.feature.player.StartOptions
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.LiveTuning
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What becomes of a stream that the player can't bring back to live by itself: after a long pause, or at all. */
@Suppress("MagicNumber", "TooManyFunctions")
@OptIn(ExperimentalCoroutinesApi::class)
class LostPlaceTest {
    private val player = FakeApplePlayer()

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun tuning(target: Duration?) = LiveTuning(target, null, null, 1f, 1f)

    /** An engine with [player] and a loaded stream. */
    private fun loadedTest(
        play: Boolean = true,
        reply: Reply = kickIsLive,
        keepsItsPlace: Duration = Duration.INFINITE,
        block: suspend TestScope.(engine: ApplePlayerEngine) -> Unit,
    ) = runTest {
        val core = testCore(reply = reply)
        val engine =
            ApplePlayerEngine(
                TestDispatchers(StandardTestDispatcher(testScheduler)),
                keepsItsPlace = keepsItsPlace,
                timeSource = testScheduler.timeSource,
            )
        engine.attach(player)
        val options =
            StartOptions(
                variant = null,
                audioOnly = false,
                speed = 1f,
                tuning = tuning(null),
                profile = BufferProfile.entries.first(),
                media = MediaInfo("", "", null),
                play = play,
            )
        engine.prepare(core.resolved(ChannelRef(Platform.KICK, "somechannel")), options)
        player.calls.clear()
        block(engine)
        core.close()
    }

    private fun tvTest(
        play: Boolean = true,
        reply: Reply = kickIsLive,
        block: suspend TestScope.(engine: ApplePlayerEngine) -> Unit,
    ) = loadedTest(play, reply, TV_KEEPS_ITS_PLACE, block)

    @Test
    fun afterALongPauseItPlaysFromANewLoad() =
        tvTest { engine ->
            val old = player.loads.single()
            engine.setLiveTuning(tuning(9.seconds))
            engine.onState(old.id, ApplePlayerState.PLAYING)
            player.calls.clear()
            engine.pause()
            // The report of that pause comes later, and doesn't begin a new one.
            delay(1.seconds)
            engine.onState(old.id, ApplePlayerState.PAUSED)
            delay(45.seconds)

            engine.play()

            assertEquals(listOf("pause", "load"), player.calls)
            val new = player.loads.last()
            assertEquals(old.address, new.address)
            assertEquals(9.0, new.behindLive)
            assertTrue(new.play)
            assertEquals(EngineState.Buffering, engine.state.value)
            assertNotNull(engine.playlist(old.id, playerAddress(KICK_MEDIA_URL)), "its picture is still on screen")

            engine.onState(new.id, ApplePlayerState.PLAYING)
            engine.pause()
            delay(40.seconds)
            engine.play()
            assertEquals(
                listOf("pause", "load", "pause", "seekToLive", "play"),
                player.calls,
                "the next pause is counted anew",
            )
        }

    @Test
    fun aShorterPauseIsNoNewLoad() =
        tvTest { engine ->
            repeat(3) {
                engine.pause()
                delay(44.seconds)
                engine.play()
                engine.onState(player.loads.last().id, ApplePlayerState.PLAYING)
            }

            assertEquals(1, player.loads.size)
        }

    @Test
    fun onAnIPhoneNoPauseIsTooLong() =
        loadedTest { engine ->
            engine.pause()
            delay(10.minutes)
            engine.play()

            assertEquals(listOf("pause", "seekToLive", "play"), player.calls)
        }

    @Test
    fun aStreamThatWasPreparedPausedIsLoadedAgainToo() =
        tvTest(play = false) { engine ->
            delay(46.seconds)
            engine.play()

            assertEquals(listOf("load"), player.calls)
            assertTrue(player.loads.last().play)
        }

    /** The player plays by itself after an interruption. */
    @Test
    fun aLongPauseThatTheSystemEndsCountsToo() =
        tvTest { engine ->
            val old = player.loads.last().id
            engine.onState(old, ApplePlayerState.PAUSED)
            delay(46.seconds)
            engine.onState(old, ApplePlayerState.BUFFERING)
            assertTrue(player.calls.isEmpty())

            engine.onState(old, ApplePlayerState.PLAYING)

            assertEquals(listOf("load"), player.calls)
            assertEquals(EngineState.Buffering, engine.state.value)
            engine.onState(old, ApplePlayerState.PLAYING)
            assertEquals(EngineState.Buffering, engine.state.value)
        }

    @Test
    fun aRefusedJumpToLiveIsANewLoad() =
        loadedTest { engine ->
            val old = player.loads.last().id
            engine.onState(old, ApplePlayerState.PLAYING)
            engine.seekToLive()
            engine.onJumpRefused(old)

            assertEquals(listOf("seekToLive", "load"), player.calls)
            assertTrue(player.loads.last().play)
            assertEquals(EngineState.Buffering, engine.state.value)

            // The answers to what the old load was asked come late.
            engine.onJumpRefused(old)
            assertEquals(2, player.loads.size)
        }

    @Test
    fun aRefusedJumpOfAPausedStreamStaysPaused() =
        loadedTest { engine ->
            engine.pause()
            engine.seekToLive()
            engine.onJumpRefused(player.loads.last().id)

            assertFalse(player.loads.last().play)
            assertEquals(EngineState.Paused, engine.state.value)
        }

    @Test
    fun aRefusedJumpAfterTheEndChangesNothing() =
        loadedTest { engine ->
            engine.onState(player.loads.last().id, ApplePlayerState.ENDED)
            engine.onJumpRefused(player.loads.last().id)
            assertEquals(EngineState.Ended, engine.state.value)
            engine.stop()
            engine.onJumpRefused(player.loads.last().id)

            assertEquals(1, player.loads.size)
            assertEquals(EngineState.Idle, engine.state.value)
        }

    /** The grant in an address runs out in a pause of many minutes. The session then gets a new one by itself. */
    @Test
    fun anAddressThatRanOutInThePauseIsNoFailureYet() {
        var hasRunOut = false
        tvTest(reply = { request ->
            if (request.url.toString() == KICK_MASTER_URL && hasRunOut) {
                respond("", HttpStatusCode.Forbidden)
            } else {
                kickIsLive(request)
            }
        }) { engine ->
            val load = player.loads.single()
            // The session answers this one with what it has read already.
            assertNotNull(engine.playlist(load.id, load.address))
            engine.pause()
            hasRunOut = true
            delay(30.minutes)
            val first = testScheduler.currentTime
            engine.play()
            val asked = async { engine.playlist(player.loads.last().id, load.address) }
            delay(7.seconds)
            assertTrue(asked.isActive, "a new address may still come")
            assertNull(asked.await())
            assertEquals(8_000, testScheduler.currentTime - first)
        }
    }
}
