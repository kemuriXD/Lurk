package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.os.Bundle
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.session.SessionCommand
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.MediaInfo
import io.github.kemurixd.lurk.feature.player.StartOptions
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.LiveTuning
import io.github.kemurixd.lurk.playback.PlaylistFetcher
import io.github.kemurixd.lurk.playback.Variant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MASTER = "https://usher.example.net/api/channel/hls/streamer1.m3u8?token=t&sig=s"
private val P1080 = Variant("1080p60", "https://edge.example.net/1080p60.m3u8?token=a", 8_000_000, 1920, 1080, 60f)
private val P720 =
    Variant("720p60", "https://video-weaver.example.net/v1/playlist/720p60.m3u8?sig=b", 3_422_999, 1280, 720, 60f)
private val P160 = Variant("160p", "https://edge.example.net/160p.m3u8?token=c", 230_000, 284, 160, 30f)
private val AUDIO = Variant("audio_only", "https://edge.example.net/audio_only.m3u8?token=d", 160_000, audioOnly = true)

private val INFO = MediaInfo("Streamer One", "Speedrunning all night", "https://img.example.net/avatar.png")

private val NO_SEGMENTS = DataSource.Factory { error("No segment loads in these tests") }

/** Every playlist fails at once, so the test player never reaches the network. */
private object OfflineFetcher : PlaylistFetcher {
    override suspend fun fetch(url: String): Outcome<String> = Outcome.Failure(LurkError.Offline)
}

/** The service end of the engine: a local player, with gates to hold the connection or a command open. */
private class FakeLink(
    private val player: Player,
) : ControllerLink {
    var connectGate = CompletableDeferred(Unit)
    var sendGate = CompletableDeferred(Unit)
    val sent = mutableListOf<String>()
    override var onDisconnected: () -> Unit = {}

    override suspend fun connect(): Player {
        connectGate.await()
        return player
    }

    override suspend fun send(
        command: SessionCommand,
        args: Bundle,
    ) {
        sent += command.customAction
        sendGate.await()
    }

    override fun post(
        command: SessionCommand,
        args: Bundle,
    ) {
        sent += command.customAction
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class Media3PlayerEngineLoadTest {
    private val current = CurrentSession()
    private val player: ExoPlayer =
        ExoPlayer
            .Builder(ApplicationProvider.getApplicationContext())
            .setMediaSourceFactory(HlsMediaSource.Factory(PlayerDataSourceFactory(current, NO_SEGMENTS)))
            .build()
    private val link = FakeLink(player)
    private val engine = Media3PlayerEngine(link, current, PlayerStatsPublisher())

    @After
    fun release() = player.release()

    private fun source(variants: List<Variant> = listOf(P1080, P720, P160, AUDIO)) =
        StreamSource(OfflineFetcher, emptyMap(), MASTER, variants)

    private fun start(
        variant: Variant? = null,
        audioOnly: Boolean = false,
    ) = StartOptions(variant, audioOnly, 1f, LiveTuning(null, null, null, 1f, 1f), BufferProfile.BALANCED, INFO)

    private val loadedUrl get() =
        player.currentMediaItem
            ?.localConfiguration
            ?.uri
            ?.toString()

    private val videoOff get() = C.TRACK_TYPE_VIDEO in player.trackSelectionParameters.disabledTrackTypes

    @Test
    fun otherAppsSeeNoPlaylistUrl() =
        runTest {
            engine.load(source(), start())
            assertSharesNoUrl()

            engine.setVariant(P720)
            assertSharesNoUrl()

            engine.setAudioOnly(true)
            assertSharesNoUrl()
        }

    /**
     * What a controller in another process is sent of the current item (PlayerInfo.toBundleForRemoteProcess bundles
     * each window's item with toBundle, which leaves out localConfiguration), and what the platform session's MEDIA_URI
     * and queue items are built from (requestMetadata.mediaUri), hold no playlist URL.
     */
    private fun assertSharesNoUrl() {
        val item = assertNotNull(player.currentMediaItem)
        val shared = flatten(item.toBundle())
        // The artwork is a public image URL and may be shared; no playlist host, path or token may.
        assertNull(playlistMarkerIn(shared), shared)
        assertNull(item.requestMetadata.mediaUri)
        assertEquals("live", item.mediaId)
    }

    /** Every key and value in [bundle], nested bundles included, as one string. */
    private fun flatten(bundle: Bundle): String =
        bundle.keySet().joinToString(" ") { key ->
            @Suppress("DEPRECATION")
            when (val value = bundle.get(key)) {
                is Bundle -> "$key={${flatten(value)}}"
                else -> "$key=$value"
            }
        }

    @Test
    fun theItemCarriesTheMediaInfo() =
        runTest {
            engine.load(source(), start())

            val metadata = assertNotNull(player.currentMediaItem).mediaMetadata
            assertEquals("Streamer One", metadata.title)
            assertEquals("Speedrunning all night", metadata.artist)
            assertEquals("Speedrunning all night", metadata.subtitle)
            assertEquals("https://img.example.net/avatar.png", metadata.artworkUri.toString())
        }

    @Test
    fun audioOnlyUsesTheAudioVariantPlaylist() =
        runTest {
            engine.load(source(), start())
            assertEquals(MASTER, loadedUrl)

            engine.setAudioOnly(true)

            assertEquals(AUDIO.url, loadedUrl)
            assertTrue(videoOff)
            assertEquals(OfflineFetcher, current.fetcher)
        }

    @Test
    fun audioOnlyAtStartLoadsTheAudioVariantPlaylist() =
        runTest {
            engine.load(source(), start(audioOnly = true))

            assertEquals(AUDIO.url, loadedUrl)
        }

    @Test
    fun audioOnlyWithoutAudioVariantLoadsOneVariantsPlaylist() =
        runTest {
            // Kick has no audio-only rendition. With the video track type off the master's variant choice is frozen
            // wherever it was, so a bitrate pin does nothing: one variant's own playlist becomes the media item.
            engine.load(source(listOf(P1080, P720)), start(variant = P720))

            engine.setAudioOnly(true)

            assertEquals(P720.url, loadedUrl)
            assertTrue(videoOff)
            assertEquals(OfflineFetcher, current.fetcher)
        }

    @Test
    fun audioOnlyWithoutAudioVariantAfterAReloadPinsOneVariantWithVideoOn() =
        runTest {
            // After a reload the variant URLs may have lapsed, so the master stays. The pin only holds while the
            // video track is selected, so it stays on.
            engine.load(source(listOf(P1080, P720)), start())
            val reloaded = source(listOf(P1080, P720)).copy(masterUrl = "$MASTER&reload=1")
            engine.load(reloaded, start(audioOnly = true))

            assertEquals(reloaded.masterUrl, loadedUrl)
            assertFalse(videoOff)
            assertEquals(P720.bandwidth.toInt(), player.trackSelectionParameters.maxVideoBitrate)
            assertEquals(P720.bandwidth.toInt(), player.trackSelectionParameters.minVideoBitrate)
        }

    @Test
    fun audioOnlyOffRestoresMaster() =
        runTest {
            engine.load(source(), start(variant = P720))
            engine.setAudioOnly(true)

            engine.setAudioOnly(false)

            assertEquals(MASTER, loadedUrl)
            assertFalse(videoOff)
            assertEquals(P720.bandwidth.toInt(), player.trackSelectionParameters.maxVideoBitrate)
        }

    @Test
    fun aPausedStartLoadsWithoutPlaying() =
        runTest {
            engine.load(source(), start().copy(play = false))

            assertEquals(MASTER, loadedUrl)
            assertFalse(player.playWhenReady)
        }

    @Test
    fun aPausedStartReportsPausedAndNeverBuffering() =
        runTest {
            val states = mutableListOf<EngineState>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { engine.state.collect { states += it } }

            engine.load(source(), start().copy(play = false))
            assertEquals(EngineState.Paused, engine.state.value)
            shadowOf(Looper.getMainLooper()).idle()

            assertFalse(EngineState.Buffering in states, "$states")
        }

    @Test
    fun stopDuringPrepareNeverPlays() =
        runTest {
            // At each point where a prepare waits, with and without the caller being cancelled first.
            for (gate in listOf("connect", "configure")) {
                for (cancelled in listOf(true, false)) {
                    val open = CompletableDeferred<Unit>()
                    if (gate == "connect") link.connectGate = open else link.sendGate = open
                    val prepare = launch { engine.load(source(), start()) }
                    runCurrent()

                    if (cancelled) prepare.cancel()
                    engine.stop()
                    open.complete(Unit)
                    prepare.join()
                    shadowOf(Looper.getMainLooper()).idle()

                    val case = "stopped at $gate, cancelled: $cancelled"
                    assertEquals(0, player.mediaItemCount, case)
                    assertFalse(player.playWhenReady, case)
                    assertNull(current.fetcher, case)
                    assertEquals(EngineState.Idle, engine.state.value, case)
                }
            }
        }

    @Test
    fun aPauseDuringPrepareLoadsWithoutPlaying() =
        runTest {
            link.sendGate = CompletableDeferred()
            val prepare = launch { engine.load(source(), start()) }
            runCurrent()

            engine.pause()
            link.sendGate.complete(Unit)
            prepare.join()

            assertEquals(MASTER, loadedUrl)
            assertFalse(player.playWhenReady)
            assertEquals(EngineState.Paused, engine.state.value)
        }

    @Test
    fun theStreamBeforeDoesNotSpeakForTheNewOne() =
        runTest {
            engine.load(source(), start())
            link.sendGate = CompletableDeferred()
            val prepare = launch { engine.load(source(), start()) }
            runCurrent()

            player.stop()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(EngineState.Buffering, engine.state.value)

            link.sendGate.complete(Unit)
            prepare.join()
            assertEquals(EngineState.Buffering, engine.state.value)
        }

    @Test
    fun aStartPlaysByDefault() =
        runTest {
            engine.load(source(), start())

            assertTrue(player.playWhenReady)
        }

    @Test
    fun audioOnlySwapKeepsTheEngineBuffering() =
        runTest {
            val stops = mutableListOf<Unit>()
            backgroundScope.launch { engine.stopRequests.collect { stops += it } }
            engine.load(source(), start())

            engine.setAudioOnly(true)
            runCurrent()
            shadowOf(Looper.getMainLooper()).idle()

            assertTrue(engine.state.value == EngineState.Buffering, "${engine.state.value}")
            assertTrue(stops.isEmpty())
        }

    @Test
    fun audioOnlyAfterAReloadFallsBackToTheMaster() =
        runTest {
            // A reload brings a new master, but the variants (and their signed URLs) are from the first resolve.
            engine.load(source(), start())
            val reloaded = source(listOf(P1080, P720, AUDIO)).copy(masterUrl = "$MASTER&reload=1")
            engine.load(reloaded, start(audioOnly = true))

            assertEquals(reloaded.masterUrl, loadedUrl)
            assertFalse(videoOff)
            assertEquals(P720.bandwidth.toInt(), player.trackSelectionParameters.maxVideoBitrate)
        }

    @Test
    fun cancelledPrepareDuringConnectLoadsNothing() =
        runTest {
            link.connectGate = CompletableDeferred()
            val prepare = launch { engine.load(source(), start()) }
            runCurrent()

            prepare.cancel()
            link.connectGate.complete(Unit)
            runCurrent()

            assertEquals(0, player.mediaItemCount)
            assertNull(current.fetcher)
            assertTrue(link.sent.isEmpty())
        }

    @Test
    fun cancelledPrepareDuringConfigureLoadsNothing() =
        runTest {
            link.sendGate = CompletableDeferred()
            val prepare = launch { engine.load(source(), start()) }
            runCurrent()
            assertEquals(listOf(PlayerCommands.CONFIGURE.customAction), link.sent)

            prepare.cancel()
            link.sendGate.complete(Unit)
            runCurrent()

            assertEquals(0, player.mediaItemCount)
            assertNull(current.fetcher)
            assertEquals(emptyMap(), current.headers)
        }
}
