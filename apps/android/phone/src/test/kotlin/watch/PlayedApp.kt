package io.github.kemurixd.lurk.android.phone.watch

import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import io.github.kemurixd.lurk.android.common.app.ChatSource
import io.github.kemurixd.lurk.android.common.app.ShownChat
import io.github.kemurixd.lurk.android.common.app.player.CurrentSession
import io.github.kemurixd.lurk.android.common.app.player.Media3PlayerEngine
import io.github.kemurixd.lurk.android.common.app.player.PlayerStatsPublisher
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.config.RemoteConfigRepository
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.storage.CacheStore
import io.github.kemurixd.lurk.core.storage.db.LurkDatabase
import io.github.kemurixd.lurk.feature.browse.LIVE_NOW
import io.github.kemurixd.lurk.feature.browse.RefreshStyle
import io.github.kemurixd.lurk.feature.browse.browseModule
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import io.github.kemurixd.lurk.feature.player.PlayerEngine
import io.github.kemurixd.lurk.feature.player.WatchViewModel
import io.github.kemurixd.lurk.feature.player.playerModule
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import io.github.kemurixd.lurk.feature.testing.FakePlayerEngine
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.inMemorySettingsStore
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.PlaybackSource
import io.github.kemurixd.lurk.playback.playbackModule
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.rules.ExternalResource
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module
import java.util.Properties
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

private val MASTER =
    """
    #EXTM3U
    #EXT-X-STREAM-INF:BANDWIDTH=3400000,RESOLUTION=1280x720,CODECS="avc1.4D401F,mp4a.40.2",FRAME-RATE=60.000,IVS-NAME="720p60"
    https://video.invalid/720p60.m3u8
    """.trimIndent()

/**
 * The real core with made-up services, for the phone's screens to run on. Everything happens on the main thread, and
 * [engine] stands in for the player.
 */
internal class PlayedApp(
    private val streams: List<Stream>,
) : ExternalResource() {
    val engine = FakePlayerEngine()
    val chat = MutableStateFlow(ChatUiState())
    val twitch = FakePlaybackSource(Platform.TWITCH)
    val service = FakeStreamingPlatform(Platform.TWITCH)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val dispatchers = TestDispatchers(Dispatchers.Main)
    private val http =
        HttpClient(
            MockEngine(
                MockEngineConfig().apply {
                    dispatcher = Dispatchers.Main
                    addHandler { respond(MASTER) }
                },
            ),
        )

    @OptIn(DelicateCoilApi::class)
    override fun before() {
        // Another test in this process may have made one, and the app sets its own.
        SingletonImageLoader.reset()
        service.topLive = { Outcome.Success(Page(streams, null)) }
        startKoin { modules(playbackModule, playerModule, browseModule, fakes()) }
    }

    override fun after() {
        scope.cancel()
        stopKoin()
    }

    private fun fakes() =
        module {
            single<DispatcherProvider> { dispatchers }
            single<Clock> { Clock.System }
            single<HttpClient> { http }
            single<NetworkStatus> {
                object : NetworkStatus {
                    override val isOnline = MutableStateFlow(true)
                    override val isMetered = MutableStateFlow(false)
                }
            }
            single<PlaybackSource> { twitch }
            single<List<StreamingPlatform>> { listOf(service) }
            single { RefreshStyle.NEW_ORDER }
            single { inMemorySettingsStore() }
            single { CacheStore(LurkDatabase(memory()), get()) }
            single { RemoteConfigRepository(get(), get(), get()) }
            single { CodecSupport.H264_ONLY }
            single(named("appScope")) { scope }
            single<PlayerEngine> { engine }
            single { ChatSource { ShownChat(chat, MutableStateFlow(ChatSettings()), onIntent = {}) } }
            // Only asked for its player, which there is none of.
            single {
                Media3PlayerEngine(
                    ApplicationProvider.getApplicationContext(),
                    CurrentSession(),
                    PlayerStatsPublisher(),
                )
            }
            viewModel { WatchViewModel(get(), get(), get(LIVE_NOW), { 3.seconds }, get()) }
        }

    private fun memory() = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LurkDatabase.Schema)
}
