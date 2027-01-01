package io.github.kemurixd.lurk.chat

import app.cash.turbine.test
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.model.Emote
import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.Backoff
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.emotes.EmoteRegistry
import io.github.kemurixd.lurk.emotes.EmoteSnapshot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

internal const val ROOM_ID = "1004839"
internal const val CHANNEL_LOGIN = "user_5700"
internal const val CLOCK_BASE_MS = 1_794_080_000_000L
internal const val TS_BASE_MS = 1_794_070_000_000L

/** A Twitch message id from the fixture files, by its last four hex digits. */
internal fun tid(suffix: String) = "10000000-0000-4000-8000-00000000$suffix"

/** A PRIVMSG line with id `m-<n>`, sent [n] seconds after a fixed base unless [sentAtMs] says otherwise. */
internal fun privmsg(
    n: Int,
    text: String = "message $n",
    login: String = "user_a",
    userId: String = "uid-$login",
    sentAtMs: Long = TS_BASE_MS + n * 1000L,
): String =
    "@badges=;color=#FFFFFF;display-name=$login;emotes=;first-msg=0;id=m-$n;mod=0;room-id=$ROOM_ID;" +
        "tmi-sent-ts=$sentAtMs;user-id=$userId;user-type= :$login!$login@$login.tmi.twitch.tv " +
        "PRIVMSG #$CHANNEL_LOGIN :$text"

internal fun clearMsg(messageId: String) =
    "@login=user_a;room-id=$ROOM_ID;target-msg-id=$messageId;tmi-sent-ts=$TS_BASE_MS " +
        ":tmi.twitch.tv CLEARMSG #$CHANNEL_LOGIN :gone"

internal fun roomState(tags: String) = "@$tags;room-id=$ROOM_ID :tmi.twitch.tv ROOMSTATE #$CHANNEL_LOGIN"

internal const val RECONNECT = ":tmi.twitch.tv RECONNECT"

internal fun recentMessages(vararg lines: String): String =
    buildJsonObject {
        put("messages", JsonArray(lines.map(::JsonPrimitive)))
        put("error", null as String?)
    }.toString()

internal fun kickFrame(line: Int): String = fixture("kick/frames.jsonl").lines()[line - 1]

internal val SESSION_EMOTE =
    Emote(
        id = "id-KEKW",
        name = "KEKW",
        provider = EmoteProvider.SEVENTV,
        scope = EmoteScope.CHANNEL,
        images = listOf(EmoteImage(1, "https://cdn.example/KEKW/1x")),
    )

internal class TestDispatchers(
    dispatcher: CoroutineDispatcher,
) : DispatcherProvider {
    override val io = dispatcher
    override val default = dispatcher
    override val main = dispatcher
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class TestClock(
    private val scheduler: TestCoroutineScheduler,
) : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(CLOCK_BASE_MS + scheduler.currentTime)
}

/** One collection of [FakeTransport.frames]: the test feeds [frames] and closes it to drop the connection. */
internal class FakeConnection(
    val openedAt: Long,
) {
    val frames = Channel<String>(Channel.UNLIMITED)

    /** True once the session stopped collecting this connection. */
    var closed = false

    fun send(vararg lines: String) = lines.forEach { check(frames.trySend(it).isSuccess) { "connection closed" } }

    fun drop(cause: Throwable? = null) {
        frames.close(cause)
    }
}

internal class FakeTransport(
    private val now: () -> Long,
) : ChatTransport {
    val connections = mutableListOf<FakeConnection>()
    var failure: (() -> Throwable)? = null

    /** Runs on each new connection before the session collects it: a server that behaves the same every time. */
    var onOpen: ((FakeConnection) -> Unit)? = null

    val last: FakeConnection get() = connections.last()

    override fun frames(): Flow<String> =
        flow {
            val connection = FakeConnection(now())
            connections += connection
            failure?.let { throw it() }
            onOpen?.invoke(connection)
            try {
                emitAll(connection.frames.consumeAsFlow())
            } finally {
                connection.closed = true
            }
        }
}

internal class FakeHistory(
    vararg responses: suspend () -> String,
) : ChatHistorySource {
    private val queue = ArrayDeque(responses.toList())
    var calls = 0

    override suspend fun fetch(): String {
        calls++
        return queue.removeFirstOrNull()?.invoke() ?: recentMessages()
    }
}

/**
 * A [StateFlow] whose collectors see every value of a burst, the way a forwarder on another thread can see each
 * update of a real one before the session gets to run.
 */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
internal class BurstStateFlow(
    initial: EmoteSnapshot,
) : StateFlow<EmoteSnapshot> {
    private val latest = MutableStateFlow(initial)
    private val bursts = Channel<List<EmoteSnapshot>>(Channel.UNLIMITED)

    override val value: EmoteSnapshot get() = latest.value
    override val replayCache: List<EmoteSnapshot> get() = listOf(value)

    override suspend fun collect(collector: FlowCollector<EmoteSnapshot>): Nothing {
        collector.emit(value)
        for (burst in bursts) burst.forEach { collector.emit(it) }
        awaitCancellation()
    }

    fun burst(snapshots: List<EmoteSnapshot>) {
        latest.value = snapshots.last()
        bursts.trySend(snapshots)
    }
}

internal class OnOffNetwork : NetworkStatus {
    override val isOnline = MutableStateFlow(true)
    override val isMetered = MutableStateFlow(false)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class Rig(
    private val scope: TestScope,
    platform: Platform = Platform.TWITCH,
    history: ChatHistorySource? = null,
    preferences: ChatPreferences = ChatPreferences(),
    selfLogin: String? = null,
    emotes: StateFlow<EmoteSnapshot>? = null,
    picture: Flow<PictureReport>? = null,
    notices: NoticeSource? = null,
) {
    val wanted = MutableStateFlow(true)
    val network = OnOffNetwork()
    val transport = FakeTransport { scope.testScheduler.currentTime }
    val registry = EmoteRegistry()
    val prefs = MutableStateFlow(preferences)
    val emissions = mutableListOf<ChatSnapshot>()
    val session =
        ChatSession(
            channel = ChatChannel(platform, ROOM_ID, CHANNEL_LOGIN),
            transport = transport,
            history = history,
            emotes = emotes ?: registry.snapshot,
            preferences = prefs,
            selfLogin = selfLogin,
            tokenizer = Tokenizer(),
            dispatchers = TestDispatchers(StandardTestDispatcher(scope.testScheduler)),
            clock = TestClock(scope.testScheduler),
            backoff = Backoff(base = 1.seconds, max = 30.seconds, random = Random(1)),
            wanted = wanted,
            network = network,
            picture = picture,
            time = scope.testScheduler.timeSource,
            notices = notices,
            batchInterval = if (picture == null) 1.seconds else 250.milliseconds,
        )

    val state: ChatSnapshot get() = session.state.value
    val ids: List<String> get() = state.items.map { it.message.id }

    /** Starts the session, recording every distinct `state` value. */
    fun start(record: Boolean = true): Rig {
        if (record) {
            scope.backgroundScope.launch(UnconfinedTestDispatcher(scope.testScheduler)) {
                session.state.collect { emissions += it }
            }
        }
        scope.backgroundScope.launch { session.run() }
        scope.runCurrent()
        return this
    }

    /** The server answers the new connection, which has the history fetched. */
    fun greet(): Rig {
        transport.last.send("{}")
        scope.runCurrent()
        return this
    }

    /** Drops the connection and waits until there is a new one. */
    fun reconnect() {
        val before = transport.connections.size
        transport.last.drop()
        scope.advanceTimeBy(30.seconds)
        scope.runCurrent()
        check(transport.connections.size == before + 1)
    }

    /** Lets the pending batch reach the ring buffer. */
    fun flush() {
        scope.advanceTimeBy(1.seconds)
        scope.runCurrent()
    }
}
