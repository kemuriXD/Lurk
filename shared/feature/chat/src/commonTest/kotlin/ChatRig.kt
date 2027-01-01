package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.auth.SessionRepository
import io.github.kemurixd.lurk.chat.ChatChannel
import io.github.kemurixd.lurk.chat.ChatEvent
import io.github.kemurixd.lurk.chat.ChatHistorySource
import io.github.kemurixd.lurk.chat.ChatSessionFactory
import io.github.kemurixd.lurk.chat.ChatTransport
import io.github.kemurixd.lurk.chat.NoticeSource
import io.github.kemurixd.lurk.chat.NoticeUpdate
import io.github.kemurixd.lurk.chat.PictureReport
import io.github.kemurixd.lurk.chat.Tokenizer
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.config.RemoteConfigRepository
import io.github.kemurixd.lurk.core.model.Channel
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.Backoff
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.network.createHttpClient
import io.github.kemurixd.lurk.core.storage.CacheStore
import io.github.kemurixd.lurk.core.storage.db.LurkDatabase
import io.github.kemurixd.lurk.emotes.EmoteApi
import io.github.kemurixd.lurk.emotes.EmoteLoader
import io.github.kemurixd.lurk.emotes.EmoteRegistry
import io.github.kemurixd.lurk.emotes.NativeEmoteSource
import io.github.kemurixd.lurk.emotes.SevenTvHealth
import io.github.kemurixd.lurk.emotes.seventv.CosmeticsRegistry
import io.github.kemurixd.lurk.emotes.seventv.SevenTvEventClient
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.InMemorySecureStore
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.inMemorySettingsStore
import io.github.kemurixd.lurk.platform.api.ChatEndpoints
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.channels.Channel as Frames

internal val A = ChannelRef(Platform.TWITCH, "streamer_a")
internal val B = ChannelRef(Platform.TWITCH, "streamer_b")
internal val KICK = ChannelRef(Platform.KICK, "streamer_k")

internal val EPOCH: Instant = Instant.parse("2026-11-07T18:00:00Z")

/** One connection to the chat of [login]: the test sends what the server would. */
internal class Line(
    val login: String,
) {
    val frames = Frames<String>(Frames.UNLIMITED)
    var closed = false

    /** A message with the id `<login>-<n>`, sent [at] the given time. */
    fun say(
        n: Int,
        text: String = "message $n",
        at: Instant = EPOCH,
    ) = send(
        "@badges=;color=#FFFFFF;display-name=user_a;emotes=;id=$login-$n;room-id=1;" +
            "tmi-sent-ts=${at.toEpochMilliseconds()};user-id=u1 " +
            ":user_a!user_a@user_a.tmi.twitch.tv PRIVMSG #$login :$text",
    )

    fun send(line: String) {
        check(frames.trySend(line).isSuccess)
    }
}

internal class OnOffNetwork : NetworkStatus {
    override val isOnline = MutableStateFlow(true)
    override val isMetered = MutableStateFlow(false)
}

/** The test says what stands above the chat that is open. */
internal class Notices : NoticeSource {
    private var updates = Frames<NoticeUpdate>(Frames.UNLIMITED)

    override fun updates(): Flow<NoticeUpdate> {
        updates = Frames(Frames.UNLIMITED)
        return updates.consumeAsFlow()
    }

    fun stands(vararg events: ChatEvent) {
        updates.trySend(NoticeUpdate.Standing(events.toList()))
    }

    fun changes(event: ChatEvent) {
        updates.trySend(NoticeUpdate.Changed(event))
    }
}

/** The real [ChatFeed], session and emote services, over fake services and on the test's clock. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ChatRig(
    private val test: TestScope,
) {
    val dispatchers = TestDispatchers(StandardTestDispatcher(test.testScheduler))
    private val clock =
        object : Clock {
            override fun now(): Instant = EPOCH + test.testScheduler.currentTime.milliseconds
        }
    val watched = MutableStateFlow(Watched())
    val network = OnOffNetwork()
    val store = inMemorySettingsStore()
    val notices = Notices()

    /** Chat shows as it comes for a channel without one here. */
    val pictures = mutableMapOf<ChannelRef, Flow<PictureReport>>()

    /** Every connection made, in order. */
    val lines = mutableListOf<Line>()
    val open: List<Line> get() = lines.filter { !it.closed }

    /** Makes the lookup of a channel fail. */
    var lookupError: LurkError? = null
    var history: (() -> String)? = null

    /** What the emote services answer by address; an empty set for anything else. */
    var emoteReply: (url: String) -> String? = { null }
    val emoteRequests = mutableListOf<String>()

    /** What the chat archives answer by address. */
    var archiveReply: suspend (url: String) -> Pair<HttpStatusCode, String> = { HttpStatusCode.NotFound to "Not found" }
    val archiveRequests = mutableListOf<String>()

    /** How often 7TV's live updates were connected to. */
    var updatesAsked = 0

    val twitch = FakeStreamingPlatform(Platform.TWITCH).also(::serveChat)
    val kick = FakeStreamingPlatform(Platform.KICK).also(::serveChat)

    private fun serveChat(platform: FakeStreamingPlatform) {
        platform.chat = { channel ->
            lookupError?.let { throw LurkException(it) }
            ChatEndpoints(
                channel = ChatChannel(platform.id, channel.id, channel.ref.login, channel.userId),
                transport = transport(channel),
                history = history?.let { answer -> ChatHistorySource { answer() } },
                sender = null,
                notices = notices,
            )
        }
    }

    private fun transport(channel: Channel) =
        ChatTransport {
            flow {
                val line = Line(channel.ref.login)
                lines += line
                try {
                    emitAll(line.frames.consumeAsFlow())
                } finally {
                    line.closed = true
                }
            }
        }

    private val work = SupervisorJob(test.backgroundScope.coroutineContext.job)
    private val scope = CoroutineScope(test.backgroundScope.coroutineContext + work)

    private val http =
        createHttpClient(
            MockEngine(
                MockEngineConfig().apply {
                    dispatcher = dispatchers.io
                    addHandler { request ->
                        val url = request.url.toString()
                        if ("//logs." in url) {
                            archiveRequests += url
                            val (status, body) = archiveReply(url)
                            return@addHandler respond(body, status)
                        }
                        emoteRequests += url
                        respond(emoteReply(url) ?: emptyReply(url), HttpStatusCode.OK)
                    }
                },
            ),
        )

    private fun emptyReply(url: String) =
        when {
            "cached/emotes/global" in url -> "[]"
            "betterttv" in url -> """{"channelEmotes":[],"sharedEmotes":[]}"""
            "frankerfacez" in url -> """{"sets":{},"default_sets":[]}"""
            else -> """{"emotes":[]}"""
        }

    private val cache = CacheStore(LurkDatabase(inMemoryDriver()), dispatchers)
    private val config = RemoteConfigRepository(http, cache, clock).config
    val sevenTv = SevenTvHealth(config, test.testScheduler.timeSource)
    private val api = EmoteApi(http, sevenTv)
    private val services =
        object : EmoteServices {
            override val sevenTv = this@ChatRig.sevenTv

            override fun loader(
                registry: EmoteRegistry,
                native: NativeEmoteSource,
            ) = EmoteLoader(api, cache, registry, config, clock, native, network = network)

            override fun updates(
                registry: EmoteRegistry,
                cosmetics: CosmeticsRegistry,
            ) = SevenTvEventClient(
                { _, _ ->
                    updatesAsked++
                    throw LurkException(LurkError.Offline)
                },
                api,
                registry,
                cosmetics,
                dispatchers,
                // A wait of nothing at all would ask again at once.
                backoff = Backoff(base = 1.seconds, max = 30.seconds, random = Random(1)),
                time = test.testScheduler.timeSource,
            )
        }

    val choices = ChatChoices(store, dispatchers, scope)
    val feed =
        ChatFeed(
            watched = watched,
            pictureOf = { pictures[it] },
            platforms = listOf(twitch, kick),
            accounts = SessionRepository(InMemorySecureStore(), emptyList(), scope),
            sessions = ChatSessionFactory(Tokenizer(), dispatchers, clock, network, test.testScheduler.timeSource),
            emotes = services,
            choices = choices,
            network = network,
            dispatchers = dispatchers,
            clock = clock,
            scope = scope,
        )
    val card =
        PersonCard(feed, listOf(twitch, kick), ChatArchive(http, config), choices, dispatchers, scope, TimeZone.UTC)
    val state: ChatUiState get() = feed.state.value
    val ids: List<String> get() = state.rows.map { it.id }

    /** Every state shown while somebody looked. */
    val seen = mutableListOf<ChatUiState>()
    private var looking: Job? = null

    /** An app starts to show chat. */
    fun look() {
        looking = test.backgroundScope.launch { feed.state.collect { seen += it } }
        test.runCurrent()
    }

    fun lookAway() {
        looking?.cancel()
        test.runCurrent()
    }

    fun openStream(channel: ChannelRef?) {
        watched.value = Watched(channel, atLive = channel != null)
        test.runCurrent()
    }

    fun wait(duration: Duration = 1.seconds) {
        test.advanceTimeBy(duration)
        test.runCurrent()
    }

    /** How many jobs the feed has running. */
    fun running(): Int = work.descendants()

    private fun Job.descendants(): Int = children.filter { it.isActive }.sumOf { 1 + it.descendants() }
}
