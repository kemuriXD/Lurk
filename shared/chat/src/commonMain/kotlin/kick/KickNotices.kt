package io.github.kemurixd.lurk.chat.kick

import io.github.kemurixd.lurk.chat.ChatEvent
import io.github.kemurixd.lurk.core.model.Prediction
import io.github.kemurixd.lurk.core.model.PredictionOutcome
import io.github.kemurixd.lurk.core.model.PredictionState
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** What stands above a Kick chat, in the shape that its live events and its web API share. */
object KickNotices {
    /** `{message, duration, pinnedBy}`, where the web API writes `pinned_by`. A duration of 0 has no end. */
    fun pin(
        pin: JsonObject,
        chatroomId: String?,
    ): ChatEvent.Pinned? {
        val message = pin.obj("message")?.let { KickMessages.chat(it, chatroomId) } ?: return null
        val by = pin.obj("pinnedBy") ?: pin.obj("pinned_by")
        return ChatEvent.Pinned(
            message = message,
            by = by?.string("username"),
            lasts =
                pin
                    .string("duration")
                    ?.toLongOrNull()
                    ?.seconds
                    ?.takeIf { it > Duration.ZERO },
        )
    }

    fun prediction(prediction: JsonObject): Prediction? {
        val id = prediction.string("id")
        val outcomes =
            (prediction["outcomes"] as? JsonArray).orEmpty().mapNotNull {
                (it as? JsonObject)?.let(
                    ::outcome,
                )
            }
        val length = prediction.string("duration")?.toLongOrNull()?.seconds
        if (id == null || outcomes.isEmpty()) return null
        return Prediction(
            id = id,
            title = prediction.string("title").orEmpty(),
            outcomes = outcomes,
            endsAt = length?.let { KickMessages.time(prediction["created_at"]) + it },
            state = state(prediction.string("state")),
            winner = prediction.string("winning_outcome_id")?.takeIf { it.isNotEmpty() },
        )
    }

    /** Named as in Twitch's tags, which is what [ChatEvent.RoomState] is made of. */
    fun rules(room: JsonObject): ChatEvent.RoomState {
        fun isOn(mode: String) = room.obj(mode)?.string("enabled") == "true"

        fun number(
            mode: String,
            key: String,
            off: String,
        ) = if (isOn(mode)) room.obj(mode)?.string(key) ?: off else off
        return ChatEvent.RoomState(
            mapOf(
                "slow" to number("slow_mode", "message_interval", off = "0"),
                "followers-only" to number("followers_mode", "min_duration", off = "-1"),
                "subs-only" to if (isOn("subscribers_mode")) "1" else "0",
                "emote-only" to if (isOn("emotes_mode")) "1" else "0",
            ),
        )
    }

    private fun outcome(outcome: JsonObject): PredictionOutcome? =
        outcome.string("id")?.let { id ->
            PredictionOutcome(
                id = id,
                title = outcome.string("title").orEmpty(),
                points = outcome.string("total_vote_amount")?.toLongOrNull() ?: 0,
                people = outcome.string("vote_count")?.toIntOrNull() ?: 0,
            )
        }

    private fun state(name: String?): PredictionState =
        when (name) {
            "ACTIVE" -> PredictionState.OPEN
            "RESOLVED" -> PredictionState.RESOLVED
            "CANCELLED", "CANCELED" -> PredictionState.CANCELLED
            else -> PredictionState.LOCKED
        }
}
