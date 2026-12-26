package io.github.kemurixd.lurk.feature.player

import app.cash.turbine.test
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.storage.BufferProfileSetting
import io.github.kemurixd.lurk.core.storage.QualitySetting
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.AD_AT_EDGE
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.AD_BEHIND
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.MEDIA
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.OTHER
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.SEGMENT_START
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.STREAM
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.WEAVER
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import io.github.kemurixd.lurk.feature.testing.testStream
import io.github.kemurixd.lurk.playback.AdState
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.PlaybackGrant
import io.github.kemurixd.lurk.playback.ProxyEndpoint
import io.github.kemurixd.lurk.playback.ProxyMode
import io.github.kemurixd.lurk.playback.ProxySettings
import io.github.kemurixd.lurk.playback.ProxyStatus
import io.github.kemurixd.lurk.playback.RollType
import io.github.kemurixd.lurk.playback.TokenFlags
import io.github.kemurixd.lurk.playback.Variant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class NowPlayingTest {
    @Test
    fun openResolvesAndPreparesExpanded() =
        runTest {
            val rig = PlayerRig(this)

            rig.open()

            val prepared = rig.engine.prepared.single()
            assertEquals(STREAM.channel, prepared.stream.channel)
            assertEquals(FakePlaybackSource.MASTER, prepared.stream.masterUrl)
            assertNull(prepared.start.variant)
            assertEquals(STREAM, rig.state.stream)
            assertEquals(PlayerHostState.Expanded, rig.state.host)
            assertEquals(Phase.Buffering, rig.state.phase)
            assertEquals(4, rig.state.variants.size)
            assertNull(rig.state.variant)
        }

    @Test
    fun openTellsTheEngineWhatTheMediaControlsShow() =
        runTest {
            val rig = PlayerRig(this)

            rig.open()

            assertEquals(
                MediaInfo("Streamer One", "Test stream", null),
                rig.engine.prepared
                    .single()
                    .start.media,
            )
        }

    @Test
    fun mediaInfoFallsBackAndNeverSaysNull() {
        val untitled =
            testStream(
                Platform.TWITCH,
                displayName = "",
                title = "",
                category = Category(Platform.TWITCH, "42", "Retro Racers", null),
            ).copy(avatarUrl = "https://img.example/avatar.png", thumbnailUrl = "https://img.example/thumb.jpg")
        assertEquals(MediaInfo("streamer1", "Retro Racers", "https://img.example/avatar.png"), mediaInfoOf(untitled))

        val bare = testStream(Platform.KICK, title = " ").copy(thumbnailUrl = "https://img.example/thumb.jpg")
        assertEquals(MediaInfo("Streamer One", "", "https://img.example/thumb.jpg"), mediaInfoOf(bare))
    }

    @Test
    fun resolveFailureFails() =
        runTest {
            val rig = PlayerRig(this)
            rig.source.next = { Outcome.Failure(LurkError.IntegrityRequired) }

            rig.open()

            assertEquals(Phase.Failed(LurkError.IntegrityRequired), rig.state.phase)
            assertEquals(PlayerHostState.Expanded, rig.state.host)
            assertTrue(rig.engine.prepared.isEmpty())
        }

    @Test
    fun latestOpenWins() =
        runTest {
            val rig = PlayerRig(this)
            val gate = CompletableDeferred<Unit>()
            var firstGrantResumed = false
            rig.source.onGrant = { call ->
                if (call == 0) {
                    gate.await()
                    firstGrantResumed = true
                }
            }

            rig.open(STREAM)
            assertEquals(1, rig.source.calls)
            rig.open(OTHER)
            gate.complete(Unit)
            runCurrent()

            // The first grant was cancelled while it waited, so its session never existed.
            assertFalse(firstGrantResumed)
            assertEquals(2, rig.source.calls)
            assertEquals(listOf(OTHER.channel), rig.engine.prepared.map { it.stream.channel })
            assertEquals(OTHER, rig.state.stream)
            assertEquals(Phase.Buffering, rig.state.phase)
        }

    @Test
    fun openClosesPreviousSession() =
        runTest {
            val rig = PlayerRig(this)
            rig.media = AD_AT_EDGE
            rig.open(STREAM)
            rig.loadMedia()
            val first = rig.engine.current.session
            assertIs<AdState.Playing>(first.adState.value)

            rig.open(OTHER)

            // A closed session publishes no ad state.
            assertEquals(AdState.None, first.adState.value)
            assertEquals(2, rig.engine.stopCalls)
            assertEquals(2, rig.engine.prepared.size)
            assertEquals(AdState.None, rig.state.adState)
        }

    @Test
    fun qualityDefaultReadOnceAtOpen() =
        runTest {
            val rig = PlayerRig(this)
            rig.settings { it.copy(qualityWifi = QualitySetting.P1080, qualityMobile = QualitySetting.P480) }
            rig.network.isMetered.value = true

            rig.open()

            assertEquals(
                480,
                rig.engine.prepared
                    .single()
                    .start.variant
                    ?.height,
            )
            assertEquals(480, rig.state.variant?.height)

            rig.network.isMetered.value = false
            runCurrent()

            assertTrue(rig.engine.variants.isEmpty())
            assertEquals(480, rig.state.variant?.height)
        }

    @Test
    fun audioOnlyDefaultStartsAudioOnly() =
        runTest {
            val rig = PlayerRig(this)
            rig.settings { it.copy(qualityWifi = QualitySetting.AUDIO_ONLY) }

            rig.open()

            val start =
                rig.engine.prepared
                    .single()
                    .start
            assertTrue(start.audioOnly)
            assertEquals(true, start.variant?.audioOnly)
            assertTrue(rig.state.audioOnly)
        }

    @Test
    fun reloadEventRepreparesEngine() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.status = { url -> if (url.startsWith(WEAVER)) 403 else null }

            rig.loadMedia()

            val (first, second) = rig.engine.prepared
            assertEquals(FakePlaybackSource.MASTER_2, second.stream.masterUrl)
            assertSame(first.stream.session, second.stream.session)
            assertEquals(first.start, second.start)
        }

    @Test
    fun startUsesDefaultSpeedAndCatchUpCap() =
        runTest {
            val rig = PlayerRig(this)
            rig.settings {
                it.copy(defaultSpeed = 1.25f, catchUpCap = 1.02f, bufferProfile = BufferProfileSetting.STABLE)
            }

            rig.open()

            val start =
                rig.engine.prepared
                    .single()
                    .start
            assertEquals(1.25f, start.speed)
            assertEquals(1.02f, start.tuning.maxSpeed)
            assertEquals(BufferProfile.STABLE, start.profile)
            assertEquals(1.25f, rig.state.speed)
        }

    @Test
    fun catchUpCapNeverAboveThePolicyMaximum() =
        runTest {
            val rig = PlayerRig(this)
            rig.settings { it.copy(catchUpCap = 1.5f) }

            rig.open()

            assertEquals(
                1.05f,
                rig.engine.prepared
                    .single()
                    .start.tuning.maxSpeed,
            )
        }

    @Test
    fun segmentArrivalAppliesLiveTarget() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()

            rig.loadMedia()

            assertEquals(
                5.seconds,
                rig.lastTarget(),
            )
        }

    @Test
    fun twitchPreparesAtTheLowLatencyTargetBeforeAnySegmentArrives() =
        runTest {
            // Without a target on the media item, Media3 starts 3 x TARGETDURATION (18 s on Twitch) behind live.
            val rig = PlayerRig(this)

            rig.open()

            val tuning =
                rig.engine.prepared
                    .single()
                    .start.tuning
            assertEquals(5.seconds, tuning.targetOffset)
            assertEquals(1.05f, tuning.maxSpeed)
        }

    @Test
    fun kickTakesItsSegmentFromTheEngine() =
        runTest {
            val rig = kickRig(this)
            rig.open(testStream(Platform.KICK))
            assertNull(
                rig.engine.prepared
                    .single()
                    .start.tuning.targetOffset,
            )

            rig.engine.emit(EngineState.Playing)
            rig.engine.stats.value = stats(latency = 6.seconds, segment = 2.seconds)
            runCurrent()

            assertEquals(5.seconds, rig.lastTarget())
            assertEquals(0, rig.engine.seekToLiveCalls)
        }

    @Test
    fun firstTargetJumpsToLiveWhenFarBehind() =
        runTest {
            val rig = kickRig(this)
            rig.open(testStream(Platform.KICK))
            rig.engine.emit(EngineState.Playing)

            rig.engine.stats.value = stats(latency = 25.seconds, segment = 2.seconds)
            runCurrent()
            rig.engine.stats.value = stats(latency = 24.seconds, segment = 2.seconds)
            runCurrent()

            assertEquals(5.seconds, rig.lastTarget())
            assertEquals(1, rig.engine.seekToLiveCalls)
        }

    @Test
    fun theStatsOfThePreviousStreamAreNotTaken() =
        runTest {
            // A fast re-resolve can prepare before the engine has dropped the last stream's stats.
            val rig = kickRig(this)
            rig.engine.stats.value = stats(latency = 30.seconds, segment = 6.seconds)
            rig.open(testStream(Platform.KICK))
            runCurrent()
            assertNull(rig.lastTarget())
            assertEquals(0, rig.engine.seekToLiveCalls)

            rig.engine.stats.value = stats(latency = 6.seconds, segment = 2.seconds)
            rig.engine.emit(EngineState.Playing)
            runCurrent()

            assertEquals(5.seconds, rig.lastTarget())
        }

    @Test
    fun stallAppliesBackoff() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()

            rig.engine.stall()
            runCurrent()

            assertEquals(
                7.seconds,
                rig.lastTarget(),
            )
        }

    @Test
    fun backoffStepsDownAfterSteadyPeriod() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()
            rig.engine.stall()
            runCurrent()
            val calls = rig.engine.liveTunings.size

            advanceTimeBy(59.seconds)
            runCurrent()
            assertEquals(calls, rig.engine.liveTunings.size)

            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(calls + 1, rig.engine.liveTunings.size)
            assertEquals(
                5.seconds,
                rig.lastTarget(),
            )

            advanceTimeBy(10.minutes)
            runCurrent()
            assertEquals(calls + 1, rig.engine.liveTunings.size)
        }

    @Test
    fun backoffStepsDownOneSegmentPerSteadyPeriod() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()
            rig.engine.stall()
            rig.engine.stall()
            runCurrent()
            assertEquals(9.seconds, rig.lastTarget())
            val calls = rig.engine.liveTunings.size

            advanceTimeBy(60.seconds)
            runCurrent()
            assertEquals(7.seconds, rig.lastTarget())

            advanceTimeBy(60.seconds)
            runCurrent()
            assertEquals(5.seconds, rig.lastTarget())
            assertEquals(calls + 2, rig.engine.liveTunings.size)

            advanceTimeBy(10.minutes)
            runCurrent()
            assertEquals(calls + 2, rig.engine.liveTunings.size)
        }

    @Test
    fun backoffResetsOnNewOpen() =
        runTest {
            val rig = PlayerRig(this)
            rig.open(STREAM)
            rig.loadMedia()
            rig.engine.stall()
            runCurrent()
            assertEquals(
                7.seconds,
                rig.lastTarget(),
            )

            rig.open(OTHER)
            rig.loadMedia()

            assertEquals(
                5.seconds,
                rig.lastTarget(),
            )
        }

    @Test
    fun lowLatencyOffDropsTheTarget() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()

            rig.nowPlaying.setLowLatency(false)
            runCurrent()

            val tuning = rig.engine.liveTunings.last()
            assertNull(tuning.targetOffset)
            assertEquals(1f, tuning.maxSpeed)
            assertEquals(false, rig.state.lowLatency)
        }

    @Test
    fun engineBufferingShowsReconnectingNotError() =
        runTest {
            val rig = PlayerRig(this)
            rig.nowPlaying.state.map { it.phase }.distinctUntilChanged().test {
                assertEquals(Phase.Idle, awaitItem())
                rig.open()
                assertEquals(Phase.Resolving, awaitItem())
                assertEquals(Phase.Buffering, awaitItem())

                rig.engine.emit(EngineState.Playing)
                runCurrent()
                assertEquals(Phase.Playing, awaitItem())

                rig.engine.emit(EngineState.Buffering)
                runCurrent()
                assertEquals(Phase.Buffering, awaitItem())
                advanceTimeBy(3_100.milliseconds)
                assertEquals(Phase.Reconnecting, awaitItem())

                rig.engine.emit(EngineState.Playing)
                runCurrent()
                assertEquals(Phase.Playing, awaitItem())
            }
        }

    @Test
    fun endedClosesSessionAndStopsReloads() =
        runTest {
            val rig = PlayerRig(this)
            rig.media = AD_AT_EDGE
            rig.open()
            rig.loadMedia()
            val session = rig.engine.current.session
            rig.engine.emit(EngineState.Playing)
            runCurrent()

            rig.engine.emit(EngineState.Ended)
            runCurrent()

            assertEquals(Phase.Ended, rig.state.phase)
            assertEquals(STREAM, rig.state.stream)
            assertEquals(AdState.None, session.adState.value)

            rig.status = { url -> if (url.startsWith(WEAVER)) 403 else null }
            session.fetch(MEDIA)
            runCurrent()
            assertEquals(1, rig.source.calls)
            assertEquals(1, rig.engine.prepared.size)
        }

    @Test
    fun stopClosesSessionAndHides() =
        runTest {
            val rig = PlayerRig(this)
            rig.media = AD_AT_EDGE
            rig.open()
            rig.loadMedia()
            val session = rig.engine.current.session

            rig.nowPlaying.stop()
            runCurrent()

            assertEquals(AdState.None, session.adState.value)
            assertEquals(NowPlayingState(host = PlayerHostState.Hidden), rig.state)
            assertEquals(2, rig.engine.stopCalls)
        }

    @Test
    fun stopCancelsAResolveInFlight() =
        runTest {
            val rig = PlayerRig(this)
            val gate = CompletableDeferred<Unit>()
            rig.source.onGrant = { gate.await() }
            rig.open()

            rig.nowPlaying.stop()
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            assertTrue(rig.engine.prepared.isEmpty())
            assertEquals(PlayerHostState.Hidden, rig.state.host)
        }

    @Test
    fun serviceStopRequestStops() =
        runTest {
            val rig = PlayerRig(this)
            rig.media = AD_AT_EDGE
            rig.open()
            rig.loadMedia()
            val session = rig.engine.current.session
            assertIs<AdState.Playing>(session.adState.value)

            rig.engine.requestStop()
            runCurrent()

            assertEquals(AdState.None, session.adState.value)
            assertEquals(PlayerHostState.Hidden, rig.state.host)
            assertNull(rig.state.stream)
            assertEquals(2, rig.engine.stopCalls)
        }

    @Test
    fun sleepTimerStopsAtTime() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            val session = rig.engine.current.session

            rig.nowPlaying.setSleepTimer(30.minutes)
            runCurrent()
            assertEquals(rig.clock.now() + 30.minutes, rig.state.sleepAt)
            // An ad is on screen when the timer fires, so a closed session can be told from an open one.
            rig.media = AD_AT_EDGE

            advanceTimeBy(30.minutes - 1.milliseconds)
            runCurrent()
            assertEquals(PlayerHostState.Expanded, rig.state.host)

            rig.loadMedia()
            assertIs<AdState.Playing>(session.adState.value)
            advanceTimeBy(1.milliseconds)
            runCurrent()
            assertEquals(AdState.None, session.adState.value)
            assertEquals(PlayerHostState.Hidden, rig.state.host)
            assertNull(rig.state.sleepAt)
            assertEquals(2, rig.engine.stopCalls)
        }

    @Test
    fun clearingTheSleepTimerKeepsPlaying() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.nowPlaying.setSleepTimer(30.minutes)
            runCurrent()

            rig.nowPlaying.setSleepTimer(null)
            runCurrent()
            advanceTimeBy(1.days)
            runCurrent()

            assertNull(rig.state.sleepAt)
            assertEquals(PlayerHostState.Expanded, rig.state.host)
            assertEquals(1, rig.engine.stopCalls)
        }

    @Test
    fun resyncSeeksToLiveWhenBehind() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()
            rig.engine.stats.value = stats(latency = 7.5.seconds)

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(1, rig.engine.seekToLiveCalls)
        }

    @Test
    fun resyncNoopAtLive() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()

            rig.engine.stats.value = stats(latency = 6.seconds)
            rig.nowPlaying.resync()
            runCurrent()
            // Exactly one segment past the 5 s target is still at live.
            rig.engine.stats.value = stats(latency = 7.seconds)
            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(0, rig.engine.seekToLiveCalls)
            assertEquals(1, rig.source.calls)
        }

    @Test
    fun resyncWithoutLiveTargetUsesThePolicyTarget() =
        runTest {
            val kick = FakePlaybackSource(Platform.KICK)
            kick.next = { Outcome.Success(PlaybackGrant(FakePlaybackSource.MASTER)) }
            val rig = PlayerRig(this, source = kick)
            rig.open(testStream(Platform.KICK))

            rig.engine.stats.value = stats(latency = 6.seconds)
            rig.nowPlaying.resync()
            runCurrent()
            assertEquals(0, rig.engine.seekToLiveCalls)

            rig.engine.stats.value = stats(latency = 8.seconds)
            rig.nowPlaying.resync()
            runCurrent()
            assertEquals(1, rig.engine.seekToLiveCalls)
        }

    @Test
    fun expandingAPausedMiniSeeksToLiveAndPlays() =
        runTest {
            // Mini paused for 40 s, then tapped: the stale buffer must not play.
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()
            rig.engine.emit(EngineState.Paused)
            runCurrent()
            rig.engine.stats.value = stats(latency = 45.seconds)

            rig.nowPlaying.resync(play = true)
            runCurrent()

            assertEquals(1, rig.engine.seekToLiveCalls)
            assertEquals(1, rig.engine.playCalls)
        }

    @Test
    fun foregroundReturnSeeksToLiveButStaysPaused() =
        runTest {
            // The pause may have been the system's (headphones out, focus lost): a return never starts audio.
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()
            rig.engine.emit(EngineState.Paused)
            runCurrent()
            rig.engine.stats.value = stats(latency = 45.seconds)

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(1, rig.engine.seekToLiveCalls)
            assertEquals(0, rig.engine.playCalls)
        }

    @Test
    fun resyncWhilePausedWithoutALatencySeeksToLive() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.engine.emit(EngineState.Paused)
            runCurrent()

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(1, rig.engine.seekToLiveCalls)
            assertEquals(0, rig.engine.playCalls)
        }

    @Test
    fun expandingAPausedMiniAtLiveOnlyPlays() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()
            rig.engine.emit(EngineState.Paused)
            runCurrent()
            rig.engine.stats.value = stats(latency = 6.seconds)

            rig.nowPlaying.resync(play = true)
            runCurrent()

            assertEquals(0, rig.engine.seekToLiveCalls)
            assertEquals(1, rig.engine.playCalls)
        }

    @Test
    fun resyncAfterEndedReResolves() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.engine.emit(EngineState.Ended)
            runCurrent()
            rig.nowPlaying.setHost(PlayerHostState.Mini)

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(2, rig.source.calls)
            assertEquals(2, rig.engine.prepared.size)
            assertEquals(Phase.Buffering, rig.state.phase)
            assertEquals(PlayerHostState.Mini, rig.state.host)
        }

    @Test
    fun reloadReResolves() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            val first = rig.engine.current.session

            rig.nowPlaying.reload()
            runCurrent()

            assertEquals(2, rig.source.calls)
            assertEquals(2, rig.engine.prepared.size)
            assertTrue(first !== rig.engine.current.session)
        }

    @Test
    fun adStateAndProxyStatusFollowSession() =
        runTest {
            val rig = PlayerRig(this)
            rig.proxy.value = ProxySettings(ProxyMode.ALWAYS, listOf(ProxyEndpoint.Http("127.0.0.1", 8080)))
            rig.source.next = { call ->
                Outcome.Success(FakePlaybackSource.grantFor(call).copy(tokenFlags = TokenFlags(true, false, true)))
            }
            rig.media = AD_BEHIND

            rig.open()
            rig.loadMedia()

            assertEquals(ProxyStatus.SkippedAdFree, rig.state.proxyStatus)
            assertEquals(AdState.None, rig.state.adState)

            // The playhead is inside the ad the live edge has already passed.
            rig.engine.showPlayhead(SEGMENT_START + 2.seconds)
            runCurrent()

            val ad = assertIs<AdState.Playing>(rig.state.adState)
            assertEquals(RollType.MIDROLL, ad.roll)
        }

    private fun kickRig(test: TestScope): PlayerRig {
        val kick = FakePlaybackSource(Platform.KICK)
        kick.next = { Outcome.Success(PlaybackGrant(FakePlaybackSource.MASTER, lowLatencyCapable = true)) }
        return PlayerRig(test, source = kick)
    }
}
