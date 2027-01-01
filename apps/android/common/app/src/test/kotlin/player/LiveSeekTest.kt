package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.session.SessionCommand
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.MediaInfo
import io.github.kemurixd.lurk.feature.player.PlaybackStats
import io.github.kemurixd.lurk.feature.player.StartOptions
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.LiveTuning
import io.github.kemurixd.lurk.playback.PlaylistFetcher
import io.github.kemurixd.lurk.playback.Variant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Unix time "now" for the fake live windows: the window started 30 s ago and is 30 s long. */
private const val NOW = 1_800_000_000_000L
private const val WINDOW_START = NOW - 30_000
private const val WINDOW_MS = 30_000L

/** One seek as the player received it: [positionMs] is unset for the default position. */
private data class Seek(
    val positionMs: Long,
    val command: Int,
)

/** A player holding one live (or, with [live] false, on-demand) window; it records seeks and prepares. */
private class FakeLivePlayer(
    private val live: Boolean = true,
    /** The window's own target, as HLS derives it from the playlist; unset by default. */
    private val windowTargetMs: Long = C.TIME_UNSET,
) : SimpleBasePlayer(Looper.getMainLooper()) {
    val seeks = mutableListOf<Seek>()
    var prepares = 0

    /** Every play-when-ready change the player was asked for, in order: true is play, false is pause. */
    val playWhenReadyChanges = mutableListOf<Boolean>()
    private var playWhenReady = false

    /** Where playback is in the window: 0 is the window's start, 30 s behind live. */
    var positionMs = 0L

    /** Off while the source hasn't published its window yet: the start time is unknown. */
    var windowKnown = true

    /** On until the source has said anything: the player has only its own guess at the window. */
    var placeholder = false

    /** Media items set so far; each is a new playlist entry. */
    var mediaItems = 0

    /** Bumped by [publishWindow]: the same item with a fresh window, as a loaded playlist gives. */
    private var revision = 0

    /** The source publishes a new window for the current item: a timeline change for a source update. */
    fun publishWindow() {
        revision++
        invalidateState()
        shadowOf(Looper.getMainLooper()).idle()
    }

    override fun getState(): State {
        val item =
            MediaItemData
                .Builder("live-$mediaItems")
                .setMediaItem(MediaItem.Builder().setMediaId("live").build())
                .setManifest(revision)
                .setDurationUs(WINDOW_MS * 1_000)
                .setIsDynamic(live)
                .setIsPlaceholder(placeholder)
                .apply {
                    if (live) {
                        setLiveConfiguration(
                            MediaItem.LiveConfiguration
                                .Builder()
                                .setTargetOffsetMs(windowTargetMs)
                                .build(),
                        )
                        if (windowKnown) setWindowStartTimeMs(WINDOW_START)
                        setElapsedRealtimeEpochOffsetMs(NOW - SystemClock.elapsedRealtime())
                    }
                }.build()
        return State
            .Builder()
            .setAvailableCommands(
                Player.Commands
                    .Builder()
                    .addAll(
                        Player.COMMAND_GET_TIMELINE,
                        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_PREPARE,
                        Player.COMMAND_SET_MEDIA_ITEM,
                        Player.COMMAND_PLAY_PAUSE,
                    ).build(),
            ).setPlaylist(listOf(item))
            .setPlayWhenReady(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(Player.STATE_READY)
            .setContentPositionMs(positionMs)
            .build()
    }

    override fun handleSeek(
        mediaItemIndex: Int,
        positionMs: Long,
        seekCommand: Int,
    ): ListenableFuture<*> {
        seeks += Seek(positionMs, seekCommand)
        return Futures.immediateVoidFuture()
    }

    override fun handleSetMediaItems(
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<*> {
        this.mediaItems++
        return Futures.immediateVoidFuture()
    }

    override fun handlePrepare(): ListenableFuture<*> {
        prepares++
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        playWhenReadyChanges += playWhenReady
        this.playWhenReady = playWhenReady
        return Futures.immediateVoidFuture()
    }
}

private val P1080 = Variant("1080p", "https://cdn.example.net/1080p.m3u8", 8_000_000, 1920, 1080, 60f)
private val P360 = Variant("360p", "https://cdn.example.net/360p.m3u8", 600_000, 640, 360, 30f)
private val AUDIO = Variant("audio_only", "https://cdn.example.net/audio_only.m3u8", 160_000, audioOnly = true)

private object NoFetcher : PlaylistFetcher {
    override suspend fun fetch(url: String): Outcome<String> = Outcome.Failure(LurkError.Offline)
}

private class LocalLink(
    private val player: Player,
) : ControllerLink {
    override var onDisconnected: () -> Unit = {}

    override suspend fun connect(): Player = player

    override suspend fun send(
        command: SessionCommand,
        args: Bundle,
    ) = Unit

    override fun post(
        command: SessionCommand,
        args: Bundle,
    ) = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LiveSeekTest {
    private val publisher = PlayerStatsPublisher()

    private suspend fun engineOn(
        player: Player,
        target: Duration?,
        variants: List<Variant> = emptyList(),
    ): Media3PlayerEngine {
        val engine = Media3PlayerEngine(LocalLink(player), CurrentSession(), publisher)
        val tuning = LiveTuning(target, null, null, 1f, 1f)
        engine.load(
            StreamSource(NoFetcher, emptyMap(), "https://cdn.example.net/master.m3u8", variants),
            StartOptions(null, false, 1f, tuning, BufferProfile.BALANCED, MediaInfo("Streamer One", "", null)),
        )
        return engine
    }

    @Test
    fun seekToLiveGoesToTheTunedTarget() =
        runTest {
            val player = FakeLivePlayer()
            val engine = engineOn(player, 5.seconds)

            engine.seekToLive()

            // 30 s into a window that ends now, less 5 s.
            assertEquals(Seek(25_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM), player.seeks.single())
        }

    @Test
    fun seekToLiveStopsWhereTheStreamCanBePlayed() =
        runTest {
            val player = FakeLivePlayer()
            val engine = engineOn(player, 5.seconds)
            assertEquals(5.seconds, engine.nearestToLive(5.seconds, 2.seconds))

            publisher.nearest = 14.seconds
            engine.seekToLive()

            assertEquals(14.seconds, engine.nearestToLive(5.seconds, 2.seconds))
            assertEquals(16.seconds, engine.nearestToLive(16.seconds, 2.seconds))
            assertEquals(Seek(16_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM), player.seeks.single())
        }

    @Test
    fun aStreamThatStartsTooNearLiveMovesBackOnce() {
        val player = FakeLivePlayer().apply { positionMs = 25_000 } // 5 s behind, and it can't be nearer than 14 s.
        val recovery = BehindLiveRecovery(target = { 14.seconds }, segment = { 2.seconds })

        recovery.onNewItem()
        recovery.onTimelineChanged(player, Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE)
        recovery.onTimelineChanged(player, Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE)

        assertEquals(listOf(Seek(16_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)), player.seeks)
    }

    @Test
    fun aStreamThatStartsFarEnoughBackStaysThere() {
        val player = FakeLivePlayer().apply { positionMs = 25_000 }
        val recovery = BehindLiveRecovery(target = { 5.seconds }, segment = { 2.seconds })

        recovery.onNewItem()
        recovery.onTimelineChanged(player, Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE)

        assertEquals(emptyList(), player.seeks)
    }

    /** The service can know the window a moment before the app's own controller does. */
    @Test
    fun seekToLiveBeforeThereIsAWindowWaitsForIt() =
        runTest {
            val player = FakeLivePlayer().apply { placeholder = true }
            val engine = engineOn(player, null)
            engine.setLiveTuning(TUNING_5S)

            engine.seekToLive()
            assertEquals(emptyList(), player.seeks)

            player.placeholder = false
            player.publishWindow()
            player.publishWindow()
            assertEquals(listOf(Seek(25_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)), player.seeks)
        }

    @Test
    fun seekToLiveWithoutATargetGoesToTheDefaultPosition() =
        runTest {
            val player = FakeLivePlayer()
            val engine = engineOn(player, null)

            engine.seekToLive()

            assertEquals(Seek(C.TIME_UNSET, Player.COMMAND_SEEK_TO_DEFAULT_POSITION), player.seeks.single())
        }

    @Test
    fun seekToLiveOutsideALiveWindowGoesToTheDefaultPosition() =
        runTest {
            val player = FakeLivePlayer(live = false)
            val engine = engineOn(player, 5.seconds)

            engine.seekToLive()

            assertEquals(Seek(C.TIME_UNSET, Player.COMMAND_SEEK_TO_DEFAULT_POSITION), player.seeks.single())
        }

    @Test
    fun stopDropsTheStats() =
        runTest {
            val engine = engineOn(FakeLivePlayer(), 5.seconds)
            publisher.publish(PlaybackStats(852, 480, 30f, null, 1_400_000, 10.seconds, 30.seconds, 0, 6.seconds))

            engine.stop()

            assertNull(engine.stats.value)
        }

    @Test
    fun behindLiveWindowRecoveryLandsOnTheTunedTarget() {
        val player = FakeLivePlayer()
        val recovery = BehindLiveRecovery(target = { 5.seconds }, segment = { 2.seconds })

        recovery.onError(player)
        // The re-prepared source publishes a fresh window.
        recovery.onTimelineChanged(player, Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE)

        assertEquals(1, player.prepares)
        assertEquals(
            listOf(
                Seek(C.TIME_UNSET, Player.COMMAND_SEEK_TO_DEFAULT_POSITION),
                Seek(25_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM),
            ),
            player.seeks,
        )

        // Only once per recovery.
        recovery.onTimelineChanged(player, Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE)
        assertEquals(2, player.seeks.size)
    }

    @Test
    fun behindLiveWindowRecoveryWithoutATargetStaysAtTheDefaultPosition() {
        val player = FakeLivePlayer()
        val recovery = BehindLiveRecovery(target = { null }, segment = { null })

        recovery.onError(player)
        recovery.onTimelineChanged(player, Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE)

        assertEquals(listOf(Seek(C.TIME_UNSET, Player.COMMAND_SEEK_TO_DEFAULT_POSITION)), player.seeks)
    }

    @Test
    fun theDelayKeepsGrowingWhilePaused() {
        // Coming back goes to live only when the stream is known to have fallen behind.
        val player = FakeLivePlayer().apply { positionMs = 25_000 }
        assertEquals(5.seconds, liveDelayOf(player))

        ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(40))

        assertEquals(45.seconds, liveDelayOf(player))
    }

    @Test
    fun playFarBehindLiveJumpsToTheTunedTarget() {
        // Paused long enough to sit 30 s behind live, against a 5 s target and 2 s segments.
        val player = FakeLivePlayer()
        val resume = ResumeAtLive(target = { 5.seconds }, segment = { 2.seconds })

        resume.onPlayWhenReadyChanged(player, true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)

        assertEquals(listOf(Seek(25_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)), player.seeks)
    }

    @Test
    fun playAfterAShortPauseJumpsToTheTunedTargetToo() {
        val player = FakeLivePlayer().apply { positionMs = 24_000 } // 6 s behind, a second more than the target.
        val resume = ResumeAtLive(target = { 5.seconds }, segment = { 2.seconds })

        resume.onPlayWhenReadyChanged(player, true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)

        assertEquals(listOf(Seek(25_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)), player.seeks)
    }

    /** A jump would be seen, and there is hardly anything to win. */
    @Test
    fun playAtTheTargetJustPlays() {
        for (position in listOf(24_800L, 25_000L, 26_000L)) {
            val player = FakeLivePlayer().apply { positionMs = position }
            val resume = ResumeAtLive(target = { 5.seconds }, segment = { 2.seconds })

            resume.onPlayWhenReadyChanged(player, true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)

            assertEquals(emptyList(), player.seeks, "at $position")
        }
    }

    @Test
    fun aPauseOrAPlayTheViewerDidNotAskForNeverSeeks() {
        val player = FakeLivePlayer()
        val resume = ResumeAtLive(target = { 5.seconds }, segment = { 2.seconds })

        resume.onPlayWhenReadyChanged(player, false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        resume.onPlayWhenReadyChanged(player, true, Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE)

        assertEquals(emptyList(), player.seeks)
    }

    @Test
    fun playWithoutATunedTargetMeasuresAgainstTheWindowsOwn() {
        // Low latency off: no tuned target, so the playlist's 6 s target decides, and the seek goes to the default.
        val player = FakeLivePlayer(windowTargetMs = 6_000)
        val resume = ResumeAtLive(target = { null }, segment = { null })

        resume.onPlayWhenReadyChanged(player, true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)

        assertEquals(listOf(Seek(C.TIME_UNSET, Player.COMMAND_SEEK_TO_DEFAULT_POSITION)), player.seeks)

        val close = FakeLivePlayer(windowTargetMs = 6_000).apply { positionMs = 23_800 }
        resume.onPlayWhenReadyChanged(close, true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        assertEquals(emptyList(), close.seeks)
    }

    @Test
    fun anAudioOnlySwapLandsOnTheTunedTargetOnceTheNewSourceIsReady() =
        runTest {
            val player = FakeLivePlayer()
            val engine = engineOn(player, 5.seconds, listOf(P1080, P360, AUDIO))
            player.publishWindow()
            // A fresh open starts where the playlist and the media item say: no seek of its own.
            assertEquals(emptyList(), player.seeks)

            engine.setAudioOnly(true)
            assertEquals(2, player.mediaItems)
            // Not before the new source has a window: there is nothing to seek in yet.
            assertEquals(emptyList(), player.seeks)

            player.publishWindow()
            assertEquals(listOf(Seek(25_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)), player.seeks)

            // Once per swap.
            player.publishWindow()
            assertEquals(1, player.seeks.size)
        }

    @Test
    fun aQualityChangeGoesBackToTheTunedTarget() =
        runTest {
            val player = FakeLivePlayer()
            val engine = engineOn(player, 5.seconds, listOf(P1080, P360, AUDIO))
            player.publishWindow()

            engine.setVariant(P360)

            assertEquals(listOf(Seek(25_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)), player.seeks)
        }

    @Test
    fun aQualityChangeBeforeTheWindowIsKnownWaitsForIt() =
        runTest {
            val player = FakeLivePlayer()
            val engine = engineOn(player, 5.seconds, listOf(P1080, P360, AUDIO))
            player.windowKnown = false
            player.publishWindow()

            engine.setVariant(P360)
            // No window to aim in yet: a seek now would land at the default position, not the target.
            assertEquals(emptyList(), player.seeks)

            player.windowKnown = true
            player.publishWindow()
            assertEquals(listOf(Seek(25_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)), player.seeks)
        }

    @Test
    fun anAudioOnlySwitchThatKeepsThePlaylistWaitsForTheWindowToo() =
        runTest {
            val player = FakeLivePlayer()
            val engine = engineOn(player, 5.seconds, listOf(P1080, P360, AUDIO))
            // A reload (a new route or grant): the variants' URLs are the first master's, so audio only stays on this
            // master, pinned to the lowest video variant, and loads no other playlist.
            engine.load(
                StreamSource(NoFetcher, emptyMap(), RELOADED_MASTER, listOf(P1080, P360, AUDIO)),
                StartOptions(null, false, 1f, TUNING_5S, BufferProfile.BALANCED, MediaInfo("Streamer One", "", null)),
            )
            player.windowKnown = false
            player.publishWindow()
            val items = player.mediaItems

            engine.setAudioOnly(true)
            assertEquals(items, player.mediaItems)
            // No window to aim in yet: a seek now would land at the default position, not the target.
            assertEquals(emptyList(), player.seeks)

            player.windowKnown = true
            player.publishWindow()
            assertEquals(listOf(Seek(25_000, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)), player.seeks)
        }

    /**
     * The viewer's play intent ends on a reported Paused (NowPlaying clears it), so no ordinary action may report one
     * while playing: not the open, a quality change, audio only on and off (another playlist, then back), a seek to
     * live or a fresh window. A pause-seek-play, a pause before a re-prepare or a player swap would all show here.
     */
    @Test
    fun ordinaryActionsWhilePlayingNeverReportPaused() =
        runTest {
            val player = FakeLivePlayer()
            val states = mutableListOf<EngineState>()
            val engine = Media3PlayerEngine(LocalLink(player), CurrentSession(), publisher)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { engine.state.collect { states += it } }
            engine.load(
                StreamSource(NoFetcher, emptyMap(), "https://cdn.example.net/master.m3u8", listOf(P1080, P360, AUDIO)),
                StartOptions(null, false, 1f, TUNING_5S, BufferProfile.BALANCED, MediaInfo("Streamer One", "", null)),
            )
            idle()
            player.publishWindow()

            engine.setVariant(P360)
            idle()
            engine.setAudioOnly(true)
            idle()
            player.publishWindow()
            engine.setAudioOnly(false)
            idle()
            player.publishWindow()
            engine.seekToLive()
            idle()
            player.publishWindow()

            assertFalse(
                false in player.playWhenReadyChanges,
                "the player was asked to pause: ${player.playWhenReadyChanges}",
            )
            assertFalse(EngineState.Paused in states, "Paused was reported: $states")
            assertEquals(EngineState.Playing, engine.state.value)
        }

    /** The same on a reloaded master, where audio only keeps the playlist and pins a variant instead. */
    @Test
    fun audioOnlyOnTheSamePlaylistNeverReportsPaused() =
        runTest {
            val player = FakeLivePlayer()
            val states = mutableListOf<EngineState>()
            val engine = engineOn(player, 5.seconds, listOf(P1080, P360, AUDIO))
            engine.load(
                StreamSource(NoFetcher, emptyMap(), RELOADED_MASTER, listOf(P1080, P360, AUDIO)),
                StartOptions(null, false, 1f, TUNING_5S, BufferProfile.BALANCED, MediaInfo("Streamer One", "", null)),
            )
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { engine.state.collect { states += it } }
            idle()
            player.publishWindow()
            val items = player.mediaItems

            engine.setAudioOnly(true)
            idle()
            player.publishWindow()
            engine.seekToLive()
            idle()

            assertEquals(items, player.mediaItems)
            assertFalse(
                false in player.playWhenReadyChanges,
                "the player was asked to pause: ${player.playWhenReadyChanges}",
            )
            assertFalse(EngineState.Paused in states, "Paused was reported: $states")
            assertEquals(EngineState.Playing, engine.state.value)
        }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private companion object {
        const val RELOADED_MASTER = "https://cdn.example.net/reloaded.m3u8"
        val TUNING_5S = LiveTuning(5.seconds, null, null, 1f, 1f)
    }
}
