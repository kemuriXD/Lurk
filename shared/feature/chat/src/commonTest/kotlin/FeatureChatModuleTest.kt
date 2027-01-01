package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.auth.SessionRepository
import io.github.kemurixd.lurk.chat.ChatChannel
import io.github.kemurixd.lurk.chat.ChatSessionFactory
import io.github.kemurixd.lurk.chat.chatModule
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.config.configModule
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.AlwaysOnline
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.network.WebSocketConnector
import io.github.kemurixd.lurk.core.network.createHttpClient
import io.github.kemurixd.lurk.core.storage.CacheStore
import io.github.kemurixd.lurk.core.storage.SettingsStore
import io.github.kemurixd.lurk.core.storage.db.LurkDatabase
import io.github.kemurixd.lurk.emotes.emotesModule
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.NowPlaying
import io.github.kemurixd.lurk.feature.player.PlayerEngine
import io.github.kemurixd.lurk.feature.player.playerModule
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import io.github.kemurixd.lurk.feature.testing.FakePlayerEngine
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.InMemorySecureStore
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.inMemorySettingsStore
import io.github.kemurixd.lurk.feature.testing.testStream
import io.github.kemurixd.lurk.platform.api.ChatEndpoints
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.PlaybackSource
import io.github.kemurixd.lurk.playback.playbackModule
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.testTimeSource
import org.koin.core.Koin
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

private const val MASTER = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000000\nhttps://playback.example/video.m3u8\n"

/** The real player state, chat, emote and playback modules together, with the services faked. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeatureChatModuleTest {
    private val engine = FakePlayerEngine()
    private val twitch = FakeStreamingPlatform(Platform.TWITCH)
    private var connections = 0
    private var open = 0
    private val line = Line(A.login)
    private val requests = mutableListOf<String>()

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** What the apps do today: a stream plays, and nothing shows chat. */
    @Test
    fun aStreamAloneNeverStartsChat() =
        runTest {
            withApp {
                watch(this)
                val model = get<ChatViewModel>()
                runCurrent()
                assertEquals(0, twitch.channelCalls)
                assertEquals(0, connections)
                assertTrue(requests.none { "7tv" in it || "betterttv" in it || "frankerfacez" in it })
                assertEquals(
                    A.login,
                    model.state.value.channel
                        ?.login,
                )
            }
        }

    @Test
    fun chatFollowsTheRealPlayer() =
        runTest {
            withApp {
                watch(this)
                val model = get<ChatViewModel>()
                val looking = backgroundScope.launch { model.state.collect {} }
                runCurrent()
                assertEquals(1, open)
                assertTrue(model.state.value.atLive)

                get<NowPlaying>().pause()
                runCurrent()
                assertTrue(!model.state.value.atLive)
                assertEquals(1, open)

                model.onIntent(ChatIntent.AppLeft)
                runCurrent()
                assertEquals(0, open)
                model.onIntent(ChatIntent.AppReturned)
                runCurrent()
                assertEquals(1, open)

                get<NowPlaying>().stop()
                runCurrent()
                assertEquals(ChatUiState(), model.state.value)
                assertEquals(0, open)
                looking.cancel()
            }
        }

    @Test
    fun messagesComeOutWithTheRealPicture() =
        runTest {
            withApp {
                watch(this)
                val model = get<ChatViewModel>()
                backgroundScope.launch { model.state.collect {} }
                runCurrent()
                engine.showPlayhead(EPOCH - 8.seconds)
                line.say(1, at = EPOCH)
                // The engine says every second where it is, 8 s behind.
                for (second in 1..7) {
                    advanceTimeBy(1.seconds)
                    engine.showPlayhead(EPOCH - 8.seconds + second.seconds)
                }
                runCurrent()
                assertEquals(
                    emptyList(),
                    model.state.value.rows
                        .map { it.id },
                )
                advanceTimeBy(1.seconds)
                engine.showPlayhead(EPOCH)
                advanceTimeBy(1.seconds)
                assertEquals(
                    listOf("${A.login}-1"),
                    model.state.value.rows
                        .map { it.id },
                )
            }
        }

    private fun TestScope.watch(app: Koin) {
        app.get<NowPlaying>().open(testStream(Platform.TWITCH, login = A.login))
        runCurrent()
        engine.emit(EngineState.Playing)
        runCurrent()
    }

    private suspend fun TestScope.withApp(block: suspend Koin.() -> Unit) {
        val dispatchers = TestDispatchers(StandardTestDispatcher(testScheduler))
        Dispatchers.setMain(dispatchers.main)
        twitch.chat = { channel ->
            ChatEndpoints(
                channel = ChatChannel(Platform.TWITCH, channel.id, channel.ref.login),
                transport = {
                    flow {
                        connections++
                        open++
                        try {
                            emitAll(line.frames.receiveAsFlow())
                        } finally {
                            open--
                        }
                    }
                },
                history = null,
                sender = null,
            )
        }
        val app =
            koinApplication {
                modules(
                    services(dispatchers),
                    configModule,
                    playbackModule,
                    playerModule,
                    emotesModule,
                    chatModule,
                    module {
                        single { ChatSessionFactory(get(), get(), Clock.System, get(), testTimeSource) }
                    },
                    featureChatModule,
                )
            }
        try {
            app.koin.block()
        } finally {
            app.close()
        }
    }

    private fun TestScope.services(dispatchers: DispatcherProvider) =
        module {
            single<DispatcherProvider> { dispatchers }
            single<HttpClient> { createHttpClient(MockEngine { answer(it) }) }
            single<NetworkStatus> { AlwaysOnline }
            single<WebSocketConnector> { WebSocketConnector { _, _ -> throw LurkException(LurkError.Offline) } }
            single<SettingsStore> { inMemorySettingsStore() }
            single { CacheStore(LurkDatabase(inMemoryDriver()), dispatchers) }
            single<Clock> { Clock.System }
            single<CoroutineScope>(named("appScope")) { backgroundScope }
            single { SessionRepository(InMemorySecureStore(), emptyList(), backgroundScope) }
            single<PlayerEngine> { engine }
            single<PlaybackSource> { FakePlaybackSource() }
            single { CodecSupport.H264_ONLY }
            single<List<StreamingPlatform>> { listOf(twitch, FakeStreamingPlatform(Platform.KICK)) }
        }

    private fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
        requests += request.url.toString()
        return if ("usher" in request.url.host) respond(MASTER) else respond("", HttpStatusCode.NotFound)
    }
}
