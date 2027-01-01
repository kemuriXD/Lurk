package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.MediaInfo
import io.github.kemurixd.lurk.feature.player.StartOptions
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.LiveTuning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Play after a pause goes to live, unless the picture is still near it. Here that is up to 12 s behind. */
@Suppress("MagicNumber", "TooManyFunctions")
@OptIn(ExperimentalCoroutinesApi::class)
class PlayAtLiveTest {
    private val player = FakeApplePlayer()
    private val id get() = player.loads.last().id

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** An engine whose stream plays [behind] live. */
    private fun playing(
        behind: Duration = 8.seconds,
        keepsItsPlace: Duration = Duration.INFINITE,
        block: suspend TestScope.(engine: ApplePlayerEngine) -> Unit,
    ) = runTest {
        val core = testCore(reply = kickIsLive)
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
                tuning = LiveTuning(6.seconds, null, null, 1f, 1f),
                profile = BufferProfile.entries.first(),
                media = MediaInfo("", "", null),
                play = true,
            )
        engine.prepare(core.resolved(ChannelRef(Platform.KICK, "somechannel")), options)
        engine.onState(id, ApplePlayerState.PLAYING)
        engine.onDelay(id, behind.inWholeMilliseconds / 1000.0)
        player.calls.clear()
        block(engine)
        core.close()
    }

    private suspend fun ApplePlayerEngine.pauseFor(time: Duration) {
        pause()
        onState(id, ApplePlayerState.PAUSED)
        delay(time)
    }

    @Test
    fun aShortPauseGoesOnWhereItWas() =
        playing { engine ->
            engine.pauseFor(1.seconds)
            engine.play()

            assertEquals(listOf("pause", "play"), player.calls)
        }

    @Test
    fun aLongerOneGoesToLiveFirst() =
        playing { engine ->
            for (time in listOf(10.seconds, 40.seconds, 2.minutes)) {
                player.calls.clear()
                engine.pauseFor(time)
                engine.play()

                assertEquals(listOf("pause", "seekToLive", "play"), player.calls, "$time")
                assertEquals(EngineState.Buffering, engine.state.value)
                assertNull(engine.stats.value?.latency, "the old distance says nothing any more")
                engine.onState(id, ApplePlayerState.PLAYING)
                engine.onDelay(id, 8.0)
            }
        }

    @Test
    fun onAppleTvTwoMinutesAreANewLoad() =
        playing(keepsItsPlace = TV_KEEPS_ITS_PLACE) { engine ->
            engine.pauseFor(40.seconds)
            engine.play()
            assertEquals(listOf("pause", "seekToLive", "play"), player.calls)
            engine.onState(id, ApplePlayerState.PLAYING)
            player.calls.clear()

            engine.pauseFor(2.minutes)
            engine.play()
            assertEquals(listOf("pause", "load"), player.calls)
        }

    /** Each one alone is short enough. */
    @Test
    fun shortPausesAddUp() =
        playing { engine ->
            repeat(2) {
                engine.pauseFor(2.seconds)
                engine.play()
                engine.onState(id, ApplePlayerState.PLAYING)
            }

            assertEquals(listOf("pause", "play", "pause", "seekToLive", "play"), player.calls)
        }

    @Test
    fun oneThatWasBehindAlreadyGoesToLiveAtOnce() =
        playing(behind = 20.seconds) { engine ->
            engine.pauseFor(1.seconds)
            engine.play()

            assertEquals(listOf("pause", "seekToLive", "play"), player.calls)
        }

    /** It is held again, so that nothing of the old place is seen or heard. */
    @Test
    fun aPlayByTheSystemGoesToLiveToo() =
        playing { engine ->
            player.onCall = { if (it == "pause") engine.onState(id, ApplePlayerState.PAUSED) }
            engine.onState(id, ApplePlayerState.PAUSED)
            delay(10.seconds)
            engine.onState(id, ApplePlayerState.PLAYING)

            assertEquals(listOf("pause", "seekToLive", "play"), player.calls)
            assertEquals(EngineState.Buffering, engine.state.value)
            engine.onState(id, ApplePlayerState.PLAYING)
            assertEquals(EngineState.Playing, engine.state.value)
            assertEquals(3, player.calls.size)
        }

    @Test
    fun aShortPauseThatTheSystemEndsGoesOn() =
        playing { engine ->
            engine.onState(id, ApplePlayerState.PAUSED)
            delay(1.seconds)
            engine.onState(id, ApplePlayerState.PLAYING)

            assertTrue(player.calls.isEmpty())
            assertEquals(EngineState.Playing, engine.state.value)
        }

    @Test
    fun aPauseDuringTheJumpHolds() =
        playing { engine ->
            engine.pauseFor(10.seconds)
            engine.play()
            engine.pauseFor(1.seconds)
            assertEquals(EngineState.Paused, engine.state.value)

            // The jump it is already on leads to live.
            engine.play()
            assertEquals(listOf("pause", "seekToLive", "play", "pause", "play"), player.calls)
        }

    @Test
    fun aJumpThatIsRefusedLoadsItAgain() =
        playing { engine ->
            engine.pauseFor(2.minutes)
            engine.play()
            engine.onJumpRefused(id)

            assertEquals(listOf("pause", "seekToLive", "play", "load"), player.calls)
            assertTrue(player.loads.last().play)
        }

    @Test
    fun aRefusalAfterAnotherPauseLoadsItPaused() =
        playing { engine ->
            engine.pauseFor(2.minutes)
            engine.play()
            engine.pause()
            engine.onJumpRefused(id)

            assertFalse(player.loads.last().play)
            assertEquals(EngineState.Paused, engine.state.value)
        }

    /** As on a return to the app: the paused picture is at live from then on. */
    @Test
    fun aJumpWhilePausedCountsTheTimeAnew() =
        playing { engine ->
            engine.pauseFor(30.seconds)
            engine.seekToLive()
            delay(1.seconds)
            engine.play()

            assertEquals(listOf("pause", "seekToLive", "play"), player.calls)
        }

    @Test
    fun aStallBeforeThePauseCountsToo() =
        playing { engine ->
            engine.onState(id, ApplePlayerState.BUFFERING)
            delay(20.seconds)
            engine.pauseFor(1.seconds)
            engine.play()

            assertEquals(listOf("pause", "seekToLive", "play"), player.calls)
        }

    @Test
    fun aStallIsNoPause() =
        playing { engine ->
            engine.onState(id, ApplePlayerState.BUFFERING)
            engine.onStall(id)
            delay(20.seconds)
            engine.onState(id, ApplePlayerState.PLAYING)

            assertTrue(player.calls.isEmpty())
        }
}
