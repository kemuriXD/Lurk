package io.github.kemurixd.lurk.platform.kick.chat

import io.github.kemurixd.lurk.chat.ChatEvent
import io.github.kemurixd.lurk.chat.NoticeSource
import io.github.kemurixd.lurk.chat.NoticeUpdate
import io.github.kemurixd.lurk.chat.kick.KickNotices
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.PredictionState
import io.github.kemurixd.lurk.platform.kick.api.KickApi
import io.github.kemurixd.lurk.platform.kick.api.KickBase
import io.github.kemurixd.lurk.platform.kick.api.asPathSegment
import io.github.kemurixd.lurk.platform.kick.discovery.asObject
import io.github.kemurixd.lurk.platform.kick.discovery.decode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonObject

/**
 * The pin, the prediction and the rules of one Kick chat as they stand, signed out. The chat's own connection tells of
 * every change after that, so this asks once and then does nothing. When one of the two requests fails, what the other
 * said is given before the flow fails.
 */
internal class KickNoticeSource(
    private val api: KickApi,
    private val slug: String,
) : NoticeSource {
    override fun updates(): Flow<NoticeUpdate> =
        flow {
            val answers =
                coroutineScope {
                    listOf(async { ask("chatroom", ::roomOf) }, async { ask("predictions/latest", ::predictionOf) })
                        .map { it.await() }
                }
            val events = answers.filterIsInstance<Outcome.Success<List<ChatEvent>>>().flatMap { it.value }
            if (events.isNotEmpty()) emit(NoticeUpdate.Standing(events))
            answers.firstNotNullOfOrNull { (it as? Outcome.Failure)?.error }?.let { throw LurkException(it) }
            awaitCancellation()
        }

    private suspend fun ask(
        what: String,
        read: (JsonObject) -> List<ChatEvent>,
    ): Outcome<List<ChatEvent>> =
        api.get(KickBase.API, "v2/channels/${slug.asPathSegment()}/$what", token = null).decode { read(it.asObject()) }
}

private fun roomOf(room: JsonObject): List<ChatEvent> {
    val pin = (room["pinned_message"] as? JsonObject)?.let { KickNotices.pin(it, chatroomId = null) }
    return listOf(KickNotices.rules(room), pin ?: ChatEvent.Unpinned(null))
}

/** Kick gives the last one there was, however long ago. */
private fun predictionOf(reply: JsonObject): List<ChatEvent> {
    val last = ((reply["data"] as? JsonObject)?.get("prediction") as? JsonObject)?.let(KickNotices::prediction)
    val stands = last?.state == PredictionState.OPEN || last?.state == PredictionState.LOCKED
    return listOf(ChatEvent.PredictionChanged(last.takeIf { stands }))
}
