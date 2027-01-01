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

/** Play after a pause goes back to live. What plays up to 12 s behind counts as that here. */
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

    private fun ApplePlayerEngine.plays(behind: Double) {
        onState(id, ApplePlayerState.PLAYING)
        onDelay(id, behind)
    }

    @Test
    fun aPauseOfAnyLengthEndsAtTheDistanceFromBefore() =
        playing { engine ->
            for (time in listOf(0.5.seconds, 1.seconds, 10.seconds, 40.seconds, 2.minutes)) {
                player.calls.clear()
                engine.pauseFor(time)
                engine.play()

                assertEquals(listOf("pause", "seekBehindLive 8.0", "play"), player.calls, "$time")
                assertEquals(EngineState.Buffering, engine.state.value)
                assertNull(engine.stats.value?.latency, "the old distance says nothing any more")
                engine.plays(behind = 8.0)
            }
        }

    /** A jump would be seen, and there is hardly anything to win. */
    @Test
    fun aQuickPressTwiceJustPlays() =
        playing { engine ->
            engine.pauseFor(0.2.seconds)
            engine.play()

            assertEquals(listOf("pause", "play"), player.calls)
        }

    /** Each jump lands a little off, and each quick press twice costs a little. */
    @Test
    fun manyPausesDontAddUp() =
        playing { engine ->
            repeat(5) {
                engine.pauseFor(1.5.seconds)
                engine.play()
                assertEquals("seekBehindLive 8.0", player.calls[player.calls.size - 2])
                engine.plays(behind = 8.3)
            }
            engine.pauseFor(0.1.seconds)
            engine.play()
            assertEquals("seekBehindLive 8.0", player.calls[player.calls.size - 2])
        }

    /** As after a stall, which a jump to the old place could bring back. */
    @Test
    fun aDistanceThatHasGrownByItselfIsTheNewOne() =
        playing { engine ->
            engine.pauseFor(2.seconds)
            engine.play()
            engine.plays(behind = 9.5)
            engine.pauseFor(2.seconds)
            engine.play()
            assertEquals("seekBehindLive 9.5", player.calls[player.calls.size - 2])
        }

    @Test
    fun aPauseDuringAStallKeepsTheTimeItHasLost() =
        playing { engine ->
            engine.onState(id, ApplePlayerState.BUFFERING)
            delay(2.seconds)
            engine.pauseFor(5.seconds)
            engine.play()

            assertEquals(listOf("pause", "seekBehindLive 10.0", "play"), player.calls)
        }

    /** The low delay has moved back meanwhile, so as not to stall again. */
    @Test
    fun itComesNoNearerThanItIsAskedToStay() =
        playing { engine ->
            engine.pauseFor(2.seconds)
            engine.setLiveTuning(LiveTuning(9.seconds, null, null, 1f, 1f))
            player.calls.clear()
            engine.play()

            assertEquals(listOf("seekBehindLive 9.0", "play"), player.calls)
        }

    /** The player has said nothing of its place yet. */
    @Test
    fun withoutADistanceALongPauseGoesToLive() =
        playing { engine ->
            engine.seekToLive()
            player.calls.clear()
            engine.pauseFor(1.seconds)
            engine.play()
            engine.pauseFor(10.seconds)
            engine.play()

            assertEquals(listOf("pause", "play", "pause", "seekToLive", "play"), player.calls)
        }

    @Test
    fun onAppleTvTwoMinutesAreANewLoad() =
        playing(keepsItsPlace = TV_KEEPS_ITS_PLACE) { engine ->
            engine.pauseFor(40.seconds)
            engine.play()
            assertEquals(listOf("pause", "seekBehindLive 8.0", "play"), player.calls)
            engine.onState(id, ApplePlayerState.PLAYING)
            player.calls.clear()

            engine.pauseFor(2.minutes)
            engine.play()
            assertEquals(listOf("pause", "load"), player.calls)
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
    fun aPlayByTheSystemGoesThereToo() =
        playing { engine ->
            player.onCall = { if (it == "pause") engine.onState(id, ApplePlayerState.PAUSED) }
            engine.onState(id, ApplePlayerState.PAUSED)
            delay(10.seconds)
            engine.onState(id, ApplePlayerState.PLAYING)

            assertEquals(listOf("pause", "seekBehindLive 8.0", "play"), player.calls)
            assertEquals(EngineState.Buffering, engine.state.value)
            engine.onState(id, ApplePlayerState.PLAYING)
            assertEquals(EngineState.Playing, engine.state.value)
            assertEquals(3, player.calls.size)
        }

    @Test
    fun aMomentThatTheSystemEndsGoesOn() =
        playing { engine ->
            engine.onState(id, ApplePlayerState.PAUSED)
            delay(0.2.seconds)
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

            // By then the jump has fallen behind as well.
            engine.play()
            val calls = listOf("pause", "seekBehindLive 8.0", "play")
            assertEquals(calls + calls, player.calls)
        }

    @Test
    fun aJumpThatIsRefusedLoadsItAgain() =
        playing { engine ->
            engine.pauseFor(2.minutes)
            engine.play()
            engine.onJumpRefused(id)

            assertEquals(listOf("pause", "seekBehindLive 8.0", "play", "load"), player.calls)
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
