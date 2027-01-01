package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.config.RemoteConfigRepository
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.network.createHttpClient
import io.github.kemurixd.lurk.core.storage.AppSettings
import io.github.kemurixd.lurk.core.storage.CacheStore
import io.github.kemurixd.lurk.core.storage.db.LurkDatabase
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import io.github.kemurixd.lurk.feature.testing.FakePlayerEngine
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.inMemorySettingsStore
import io.github.kemurixd.lurk.feature.testing.testStream
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.PlaybackSource
import io.github.kemurixd.lurk.playback.ProxySettings
import io.github.kemurixd.lurk.playback.playbackModule
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * [NowPlaying] over a real [io.github.kemurixd.lurk.playback.PlaylistResolver] (from `playbackModule`), a
 * [FakePlaybackSource] and a [FakePlayerEngine], with every dispatcher and clock on the test's virtual time. Playlists
 * come from a [MockEngine]: the master for any usher URL, [media] for any media playlist URL, unless [status] answers
 * first.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class PlayerRig(
    private val test: TestScope,
    codecs: CodecSupport = CodecSupport.H264_ONLY,
    val source: FakePlaybackSource = FakePlaybackSource(),
) {
    val dispatchers: DispatcherProvider = TestDispatchers(StandardTestDispatcher(test.testScheduler))
    val engine = FakePlayerEngine()
    val settings = inMemorySettingsStore()
    val network = FakeNetworkStatus()
    val proxy = MutableStateFlow(ProxySettings())
    val clock =
        object : Clock {
            override fun now(): Instant = EPOCH + test.testScheduler.currentTime.milliseconds
        }

    var media: String = LIVE_MEDIA

    /** The master playlist served for any usher URL. */
    var master: String = MASTER_TEXT

    /** Answers a playlist URL with an HTTP status instead of a body; null serves the playlist. */
    var status: (url: String) -> Int? = { null }

    private val http: HttpClient =
        createHttpClient(
            MockEngine(
                MockEngineConfig().apply {
                    dispatcher = dispatchers.io
                    addHandler { request ->
                        val url = request.url.toString()
                        val code = status(url)
                        when {
                            code != null -> respond("", HttpStatusCode.fromValue(code))
                            url.startsWith(USHER) -> respond(master, HttpStatusCode.OK, M3U8)
                            url.startsWith(WEAVER) -> respond(media, HttpStatusCode.OK, M3U8)
                            else -> respond("", HttpStatusCode.NotFound)
                        }
                    }
                },
            ),
        )

    /**
     * `playbackModule` is one shared object and Koin keeps a single's instance in its definition, so the app is
     * closed when the test ends; otherwise the next test would get this test's resolver. For the same reason these
     * tests must run one after another in a JVM, never in parallel: two live apps would share the resolver.
     */
    private val koinApp =
        koinApplication {
            modules(
                module {
                    single<DispatcherProvider> { dispatchers }
                    single<HttpClient> { http }
                    single<NetworkStatus> { network }
                    single<PlaybackSource> { source }
                    single { CacheStore(LurkDatabase(inMemoryDriver()), dispatchers) }
                    single { RemoteConfigRepository(get(), get(), clock) }
                },
                playbackModule,
            )
        }.also { app ->
            test.backgroundScope.coroutineContext.job
                .invokeOnCompletion { app.close() }
        }

    /** The service's answer to each question whether the channel is live, by its 0-based index. Not live by default. */
    var live: suspend (call: Int) -> Outcome<Boolean> = { Outcome.Success(false) }

    /** Every channel asked about, in order. */
    val liveChecks = mutableListOf<ChannelRef>()

    /** The parent of everything [nowPlaying] starts. */
    private val work = SupervisorJob(test.backgroundScope.coroutineContext.job)

    val nowPlaying =
        NowPlaying(
            resolver = koinApp.koin.get(),
            engine = engine,
            settings = settings,
            network = network,
            proxy = { proxy },
            liveCheck = { channel ->
                liveChecks += channel
                live(liveChecks.size - 1)
            },
            codecs = codecs,
            dispatchers = dispatchers,
            timeSource = test.testScheduler.timeSource,
            clock = clock,
            scope = CoroutineScope(test.backgroundScope.coroutineContext + work),
        )

    /** How many jobs [nowPlaying] has running: its timers, waits, collectors and sessions. */
    fun running(): Int = work.descendants()

    private fun Job.descendants(): Int = children.filter { it.isActive }.sumOf { 1 + it.descendants() }

    val state: NowPlayingState get() = nowPlaying.state.value

    suspend fun settings(transform: (AppSettings) -> AppSettings) = settings.update(transform)

    /** Opens [stream] and runs everything that is ready. */
    fun open(stream: Stream = STREAM) {
        nowPlaying.open(stream)
        test.runCurrent()
    }

    /** Opens [stream] and shows a picture. */
    fun watch(stream: Stream = STREAM) {
        open(stream)
        emit(EngineState.Playing)
    }

    /** The engine reports [state]; runs everything that follows at once. */
    fun emit(state: EngineState) {
        engine.emit(state)
        test.runCurrent()
    }

    /** Runs [command] and everything that follows at once. */
    fun run(command: NowPlaying.() -> Unit) {
        nowPlaying.command()
        test.runCurrent()
    }

    /** Lets [duration] pass, with everything due at its end. */
    fun wait(duration: Duration) {
        test.advanceTimeBy(duration)
        test.runCurrent()
    }

    /** Every phase [NowPlaying] passes through from now on, collected as it changes. */
    fun recordPhases(): List<Phase> {
        val phases = mutableListOf<Phase>()
        test.backgroundScope.launch(UnconfinedTestDispatcher(test.testScheduler)) {
            nowPlaying.state.collect { phases += it.phase }
        }
        return phases
    }

    /** Every answer to whether the picture is behind live from now on. */
    fun recordBehind(): List<Boolean> {
        val answers = mutableListOf<Boolean>()
        test.backgroundScope.launch(UnconfinedTestDispatcher(test.testScheduler)) {
            nowPlaying.behindLive.collect { answers += it }
        }
        return answers
    }

    /** The live target in effect: the last prepare's, or a later tuning. */
    fun lastTarget(): Duration? = engine.tuning?.targetOffset

    /** Has the engine's data source load a media playlist through the current session. */
    suspend fun loadMedia(url: String = MEDIA) {
        engine.current.session.fetch(url)
        test.runCurrent()
    }

    companion object {
        val EPOCH: Instant = Instant.parse("2026-11-15T12:00:00Z")
        val STREAM = testStream(Platform.TWITCH)
        val OTHER = testStream(Platform.TWITCH, login = "streamer2", displayName = "Streamer Two")
        const val USHER = "https://usher.example/"
        const val WEAVER = "https://video-weaver.example/"
        const val MEDIA = "https://video-weaver.example/v1/playlist/720p60.m3u8"

        private val M3U8 = headersOf(HttpHeaders.ContentType, "application/vnd.apple.mpegurl")

        val MASTER_TEXT =
            """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=8000000,RESOLUTION=1920x1080,CODECS="avc1.64002A,mp4a.40.2",FRAME-RATE=60.000,IVS-NAME="1080p60"
            https://video-weaver.example/v1/playlist/1080p60.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=3400000,RESOLUTION=1280x720,CODECS="avc1.4D401F,mp4a.40.2",FRAME-RATE=60.000,IVS-NAME="720p60"
            https://video-weaver.example/v1/playlist/720p60.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1400000,RESOLUTION=852x480,CODECS="avc1.4D401F,mp4a.40.2",FRAME-RATE=30.000,IVS-NAME="480p"
            https://video-weaver.example/v1/playlist/480p30.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=160000,CODECS="mp4a.40.2",IVS-NAME="audio_only"
            https://video-weaver.example/v1/playlist/audio_only.m3u8
            """.trimIndent()

        /** The program date-time of the first segment of every playlist here. */
        val SEGMENT_START: Instant = Instant.parse("2026-11-15T11:59:00Z")

        /** Live video in 2 s segments. */
        val LIVE_MEDIA = media(segments = 4)

        /** A 30 s stitched ad that the live edge is inside of: the session reports it at once. */
        val AD_AT_EDGE = media(segments = 3, adSeconds = 30)

        /** A 10 s stitched ad the live edge has passed: it shows only for a player whose playhead is inside it. */
        val AD_BEHIND = media(segments = 10, adSeconds = 10)

        /** A 30 s cue-only break (no ad video) that the live edge is inside of. */
        val CUE_AT_EDGE = media(segments = 3, cueSeconds = 30)

        private fun media(
            segments: Int,
            adSeconds: Int? = null,
            cueSeconds: Int? = null,
        ): String =
            buildString {
                appendLine("#EXTM3U")
                appendLine("#EXT-X-VERSION:3")
                appendLine("#EXT-X-TARGETDURATION:6")
                appendLine("#EXT-X-MEDIA-SEQUENCE:100")
                if (adSeconds != null) {
                    appendLine(
                        "#EXT-X-DATERANGE:ID=\"stitched-ad-1-1\",CLASS=\"twitch-stitched-ad\"," +
                            "START-DATE=\"$SEGMENT_START\",DURATION=$adSeconds.000," +
                            "X-TV-TWITCH-AD-POD-LENGTH=\"1\",X-TV-TWITCH-AD-ROLL-TYPE=\"MIDROLL\"",
                    )
                }
                if (cueSeconds != null) {
                    appendLine(
                        "#EXT-X-DATERANGE:ID=\"maf-ad-1\",CLASS=\"twitch-maf-ad\"," +
                            "START-DATE=\"$SEGMENT_START\",PLANNED-DURATION=$cueSeconds.000",
                    )
                }
                repeat(segments) { i ->
                    appendLine("#EXT-X-PROGRAM-DATE-TIME:${SEGMENT_START + (i * 2).seconds}")
                    appendLine("#EXTINF:2.000,live")
                    appendLine("https://video-edge.example/v1/segment/${100 + i}.ts")
                }
            }
    }
}

/** Stats for a 720p60 H.264 stream [latency] behind live, in [segment]-long segments (null: not known yet). */
internal fun stats(
    latency: Duration,
    segment: Duration? = null,
) = PlaybackStats(
    width = 1280,
    height = 720,
    frameRate = 60f,
    codec = VideoCodec.H264,
    bitrate = 3_400_000,
    bufferAhead = 10.seconds,
    latency = latency,
    droppedFrames = 0,
    segment = segment,
)

internal class FakeNetworkStatus : NetworkStatus {
    override val isOnline = MutableStateFlow(true)
    override val isMetered = MutableStateFlow(false)
}

/** How the last stream was started. */
internal fun PlayerRig.lastStart(): StartOptions = engine.prepared.last().start
