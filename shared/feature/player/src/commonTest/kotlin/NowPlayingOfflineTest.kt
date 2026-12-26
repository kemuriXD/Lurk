package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.USHER
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * A channel whose stream has ended by the time it is opened shows as offline, with nothing to retry. A stream that
 * drops while it is watched is asked about: it reconnects while the service says it is live, and ends at a no.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NowPlayingOfflineTest {
    @Test
    fun aChannelThatIsNoLongerLiveIsOfflineNotAFailure() =
        runTest {
            // A card from a list loaded a while ago: Twitch's usher answers 404 once the stream has ended.
            val rig = PlayerRig(this)
            rig.status = { url -> if (url.startsWith(USHER)) 404 else null }

            rig.open()

            assertEquals(Phase.Offline, rig.state.phase)
            assertTrue(rig.engine.prepared.isEmpty())
        }

    @Test
    fun aGrantForAChannelThatIsNotLiveIsOffline() =
        runTest {
            // Kick's grant has no playback URL once the stream is over.
            val rig = PlayerRig(this)
            rig.source.next = { Outcome.Failure(LurkError.NotFound) }

            rig.open()

            assertEquals(Phase.Offline, rig.state.phase)
        }

    @Test
    fun anOfflineChannelStaysOfflineWhenTheAppReturns() =
        runTest {
            val rig = PlayerRig(this)
            rig.source.next = { Outcome.Failure(LurkError.NotFound) }
            rig.open()

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(Phase.Offline, rig.state.phase)
            assertEquals(1, rig.source.calls)
        }

    @Test
    fun aStreamThatDropsWhileWatchedRetriesBeforeItEnds() =
        runTest {
            // An encoder drop: segments fail, and usher answers 404 until the streamer is back or gone for good.
            val rig = playing()
            rig.live = { call -> Outcome.Success(call < 2) }
            rig.source.next = { Outcome.Failure(LurkError.NotFound) }

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(2.seconds)
            assertEquals(Phase.Reconnecting, rig.state.phase)

            advanceTimeBy(1.minutes)

            // Live at the first two questions, then not: watched, so it ended, and not the never-watched offline copy.
            assertEquals(Phase.Ended, rig.state.phase)
            val calls = rig.source.calls
            assertEquals(1 + 1 + 2, calls)
            advanceTimeBy(5.minutes)
            assertEquals(calls, rig.source.calls)
        }

    @Test
    fun aStreamThatDropsAndComesBackKeepsPlaying() =
        runTest {
            val rig = playing()
            rig.live = { Outcome.Success(true) }
            rig.source.next = { call ->
                if (call ==
                    1
                ) {
                    Outcome.Failure(LurkError.NotFound)
                } else {
                    Outcome.Success(FakePlaybackSource.grantFor(call))
                }
            }

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(5.seconds)
            rig.engine.emit(EngineState.Playing)
            runCurrent()

            assertEquals(Phase.Playing, rig.state.phase)
            assertEquals(3, rig.source.calls)
        }

    @Test
    fun aStreamThatNeverPlayedAndTurnsOutOfflineIsOfflineAtOnce() =
        runTest {
            // A network failure before the first frame, then usher says the channel has no stream: it was never
            // watched, so no extra reconnects and the offline copy, not "Stream ended".
            val rig = PlayerRig(this)
            rig.open()
            rig.source.next = { Outcome.Failure(LurkError.NotFound) }

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(1.minutes)

            assertEquals(Phase.Offline, rig.state.phase)
            assertEquals(2, rig.source.calls)
        }

    @Test
    fun aWatchedStreamStaysWatchedAcrossReconnects() =
        runTest {
            // Played, dropped, and dropped again while reconnecting (before playing again): still the watched stream.
            val rig = playing()
            rig.live = { call -> Outcome.Success(call < 2) }
            val gone = Outcome.Failure(LurkError.NotFound)
            rig.source.next = { call -> if (call == 1) Outcome.Success(FakePlaybackSource.grantFor(call)) else gone }
            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(2.seconds)
            assertEquals(2, rig.engine.prepared.size)

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(5.minutes)

            assertEquals(Phase.Ended, rig.state.phase)
            assertEquals(1 + 1 + 1 + 2, rig.source.calls)
        }

    private fun TestScope.playing(): PlayerRig {
        val rig = PlayerRig(this)
        rig.open()
        rig.engine.emit(EngineState.Playing)
        runCurrent()
        return rig
    }
}
