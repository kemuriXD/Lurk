package io.github.kemurixd.lurk.platform.twitch.notices

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.chat.Heartbeat
import io.github.kemurixd.lurk.chat.NoticeSource
import io.github.kemurixd.lurk.chat.NoticeUpdate
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.config.RemoteConfig
import io.github.kemurixd.lurk.core.network.WebSocketConnection
import io.github.kemurixd.lurk.core.network.WebSocketConnector
import io.github.kemurixd.lurk.platform.twitch.discovery.instantOrNull
import io.github.kemurixd.lurk.platform.twitch.discovery.obj
import io.github.kemurixd.lurk.platform.twitch.discovery.text
import io.github.kemurixd.lurk.platform.twitch.gql.GqlClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.coroutines.coroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Twitch says something every 15 seconds. */
internal val EVENTS_QUIET = 35.seconds

private val TOPICS = listOf("polls", "predictions-channel-v1", "hype-train-events-v2", "pinned-chat-updates-v1")
private val ANSWERS_WITHIN = 5.seconds

/**
 * Polls, predictions, Hype Trains and pins of one Twitch channel, from the connection Twitch's own site has for them.
 * Always signed out, since nothing in here needs an account.
 *
 * Each collection opens one connection. What stands already is asked for once the topics have been subscribed to, so
 * that nothing slips through between the two. Times are put on the device's clock, which can be wrong.
 */
internal class TwitchNotices(
    private val gql: GqlClient,
    private val connector: WebSocketConnector,
    private val config: StateFlow<RemoteConfig>,
    private val channelId: String,
    private val clock: Clock,
    private val heartbeat: Heartbeat,
) : NoticeSource {
    private val log = Logger.withTag("TwitchNotices")

    override fun updates(): Flow<NoticeUpdate> =
        channelFlow {
            val twitch = config.value.twitch
            val connection = connector.connect("${twitch.eventsUrl}?clientId=${twitch.gqlClientId}", emptyMap())
            try {
                follow(connection)
            } finally {
                withContext(NonCancellable) { connection.close() }
            }
        }

    private suspend fun ProducerScope<NoticeUpdate>.follow(connection: WebSocketConnection) {
        var ahead = Duration.ZERO
        var unanswered = TOPICS.size
        val subscribed = CompletableDeferred<Unit>()
        heartbeat
            .watch(connection.incoming)
            .takeWhile { frame ->
                val message = read(frame)
                when (message?.text("type")) {
                    "welcome" -> {
                        ahead = instantOrNull(message.text("timestamp"))?.let { clock.now() - it } ?: Duration.ZERO
                        TOPICS.forEach { connection.send(subscription("$it.$channelId")) }
                        launch {
                            withTimeoutOrNull(ANSWERS_WITHIN) { subscribed.await() }
                            sendStanding(channel, ahead)
                        }
                    }

                    "subscribeResponse" -> {
                        if (--unanswered == 0) subscribed.complete(Unit)
                    }

                    "notification" -> {
                        val event = message.obj("notification")?.text("pubsub")?.let(::read)
                        event?.let { TwitchEvents(ahead).read(it) }?.let { send(NoticeUpdate.Changed(it)) }
                    }
                }
                message?.text("type") != "reconnect"
            }.collect {}
        // The question for what stands would keep a dead connection open.
        coroutineContext.cancelChildren()
    }

    private suspend fun sendStanding(
        into: SendChannel<NoticeUpdate>,
        ahead: Duration,
    ) {
        val variables = buildJsonObject { put("id", channelId) }
        val now = clock.now() - ahead
        when (
            val standing =
                gql.discoveryQuery(STANDING_OPERATION, STANDING_QUERY, variables) {
                    readStanding(it, now, ahead)
                }
        ) {
            is Outcome.Success -> into.send(NoticeUpdate.Standing(standing.value))
            is Outcome.Failure -> log.w { "What stands above the chat is not known: ${standing.error}" }
        }
    }

    private fun read(text: String): JsonObject? =
        try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (e: SerializationException) {
            log.w { "Skipping a frame that is not JSON (${e::class.simpleName})" }
            null
        }
}

@OptIn(ExperimentalUuidApi::class)
private fun subscription(topic: String): String =
    buildJsonObject {
        put("type", "subscribe")
        put("id", Uuid.random().toString())
        putJsonObject("subscribe") {
            put("id", Uuid.random().toString())
            put("type", "pubsub")
            putJsonObject("pubsub") { put("topic", topic) }
        }
    }.toString()
