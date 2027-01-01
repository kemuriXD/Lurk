package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.common.DeviceTime
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.network.AlwaysOnline
import io.github.kemurixd.lurk.core.network.Backoff
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.emotes.EmoteSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * One joined chat room: raw transport frames in, an immutable [ChatSnapshot] out.
 *
 * [run] starts four coroutines on `dispatchers.default`. [Connections] collects [transport] one connection at a time,
 * parses frames, batches events for [batchInterval] and handles reconnects. Two forwarders pass on [emotes] and
 * [preferences] changes. All of them only send inputs to one channel, and a single consumer of that channel owns every
 * piece of mutable state (the list, the reconnect attempt, the gap after a drop) and is the only writer of [state].
 * Nothing is shared, so nothing needs a lock.
 *
 * Messages change [state] at most once per batch; connection changes are published at once.
 *
 * With a [picture], [HoldingStage] keeps messages back until that has reached them, and [state] changes only when one
 * is let go. [time] has to go on while the device sleeps.
 *
 * [notices] are followed while there is a connection, and asked for anew with each.
 *
 * There is no connection while [wanted] is off. What has been shown stays, and once it is on again the session connects
 * and fills the gap, as after a drop: what the history has of it comes first, then what arrived in the meantime.
 */
@Suppress("LongParameterList")
class ChatSession(
    private val channel: ChatChannel,
    private val transport: ChatTransport,
    private val history: ChatHistorySource?,
    private val emotes: StateFlow<EmoteSnapshot>,
    private val preferences: StateFlow<ChatPreferences>,
    private val selfLogin: String?,
    private val tokenizer: Tokenizer,
    private val dispatchers: DispatcherProvider,
    private val clock: Clock,
    private val backoff: Backoff = Backoff(base = 1.seconds, max = 30.seconds),
    private val batchInterval: Duration = 1.seconds,
    private val wanted: StateFlow<Boolean> = MutableStateFlow(true),
    private val network: NetworkStatus = AlwaysOnline,
    private val picture: Flow<PictureReport>? = null,
    private val time: TimeSource = DeviceTime,
    private val notices: NoticeSource? = null,
) {
    private val mutableState =
        MutableStateFlow(ChatSnapshot(emptyList(), StandingNotices(), ConnectionState.CONNECTING))

    val state: StateFlow<ChatSnapshot> = mutableState.asStateFlow()

    /** Runs the session until cancelled. Call it once per session. */
    suspend fun run() {
        withContext(dispatchers.default) {
            val inputs = Channel<SessionInput>(Channel.UNLIMITED)
            // A signal only: the room reads the latest snapshot, so a burst costs one re-tokenize pass.
            launch { emotes.collect { inputs.send(SessionInput.EmotesChanged) } }
            launch { preferences.collect { inputs.send(SessionInput.Preferences(it)) } }
            val connections =
                Connections(
                    platform = channel.platform,
                    transport = transport,
                    history = { history.takeIf { preferences.value.recentMessages } },
                    wanted = wanted,
                    network = network,
                    batchInterval = batchInterval,
                    clock = clock,
                    inputs = inputs,
                )
            launch { connections.run() }
            picture?.let { launch { it.collect { report -> inputs.send(SessionInput.Picture(report)) } } }
            val joined = MutableStateFlow<Int?>(null)
            notices?.let { launch { NoticeFollower(it, inputs, time).run(joined) } }
            val room = ChatRoom(joined)
            while (true) {
                val wait = room.untilNextLook()
                val input = if (wait == null) inputs.receive() else inputs.receiveWithin(wait)
                if (input == null) room.look() else room.handle(input)
            }
        }
    }

    /** The session's mutable state. Only the coroutine that consumes the input channel touches it. */
    private inner class ChatRoom(
        /** The number of the connection; null while there is none. */
        private val joined: MutableStateFlow<Int?>,
    ) {
        private val list = ChatList(channel, ItemRules(emotes.value, preferences.value, selfLogin, tokenizer), clock)
        private val gaps = Gaps()
        private val changed = ChangedNotices()
        private var connections = 0
        private val reconnects = Reconnects(backoff, HEALTHY_AFTER)
        private var connection = ConnectionState.CONNECTING

        /** Null when chat shows as it comes, because there is no picture beside it. */
        private val stage = picture?.let { HoldingStage() }
        private val begin = time.markNow()
        private var lastLook = Duration.ZERO

        fun handle(input: SessionInput) {
            when (input) {
                is SessionInput.Batch -> {
                    if (input.events.any { it is ChatEvent.Message }) reconnects.messageArrived()
                    input.events.forEach(changed::note)
                    show(gaps.arrived(input.events))
                }

                is SessionInput.Missed -> {
                    show(gaps.filled(input.events))
                    look()
                }

                is SessionInput.Picture -> {
                    stage?.onReport(input.report, begin.elapsedNow())
                }

                is SessionInput.Connected -> {
                    reconnects.connected(input.at)
                    gaps.connected(input.fillsGap)
                    joined.value = ++connections
                    setConnection(ConnectionState.CONNECTED)
                }

                is SessionInput.Dropped -> {
                    connectionEnded()
                    onDropped(input.retryDelay)
                }

                SessionInput.Reconnecting -> {
                    connectionEnded()
                    setConnection(ConnectionState.RECONNECTING)
                }

                SessionInput.AskingForNotices -> {
                    changed.forget()
                }

                is SessionInput.Notices -> {
                    show(changed.stillTrue(input.update))
                }

                SessionInput.EmotesChanged -> {
                    if (list.changeEmotes(emotes.value)) publish()
                }

                is SessionInput.Preferences -> {
                    if (list.changePreferences(input.value)) publish()
                }
            }
        }

        private fun connectionEnded() {
            joined.value = null
            reconnects.ended(clock.now())
            show(gaps.lost())
        }

        /** Shows [events], or holds those back that the picture hasn't reached. The gap counts them as here. */
        private fun show(events: List<ChatEvent>) {
            val now = stage?.offer(events, begin.elapsedNow()) ?: events
            if (list.apply(now)) publish()
        }

        /** When to [look] again; null while nothing is held back. */
        fun untilNextLook(): Duration? =
            if (stage == null || stage.isEmpty) null else lastLook + LOOK_EVERY - begin.elapsedNow()

        /** Shows what the picture has reached by now. */
        fun look() {
            lastLook = begin.elapsedNow()
            val due = stage?.due(lastLook).orEmpty()
            if (due.isNotEmpty() && list.apply(due)) publish()
        }

        private fun onDropped(retryDelay: CompletableDeferred<Duration>) {
            // One line per outage: failed retries inside it add nothing and publish nothing.
            val announce = reconnects.startOutage()
            if (announce) list.addOutage()
            if (announce || connection != ConnectionState.RECONNECTING) {
                connection = ConnectionState.RECONNECTING
                publish()
            }
            retryDelay.complete(reconnects.nextDelay())
        }

        private fun publish() {
            mutableState.value = list.snapshot(connection)
        }

        private fun setConnection(next: ConnectionState) {
            if (connection == next) return
            connection = next
            publish()
        }
    }

    private companion object {
        val HEALTHY_AFTER = 30.seconds

        /** Often enough for chat to stay within a quarter of a second of the picture. */
        val LOOK_EVERY = 250.milliseconds
    }
}

/** Null when nothing came within [wait], and at once when that is over already, however much is waiting to be read. */
@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun ReceiveChannel<SessionInput>.receiveWithin(wait: Duration): SessionInput? =
    if (wait <= Duration.ZERO) {
        null
    } else {
        select {
            onReceive { it }
            onTimeout(wait) { null }
        }
    }
