package io.github.kemurixd.lurk.platform.twitch.notices

import io.github.kemurixd.lurk.chat.ChatEvent
import io.github.kemurixd.lurk.core.model.HypeTrain
import io.github.kemurixd.lurk.core.model.Poll
import io.github.kemurixd.lurk.core.model.PollChoice
import io.github.kemurixd.lurk.core.model.Prediction
import io.github.kemurixd.lurk.core.model.PredictionOutcome
import io.github.kemurixd.lurk.core.model.PredictionState
import io.github.kemurixd.lurk.platform.twitch.assets.objects
import io.github.kemurixd.lurk.platform.twitch.discovery.instantOrNull
import io.github.kemurixd.lurk.platform.twitch.discovery.number
import io.github.kemurixd.lurk.platform.twitch.discovery.obj
import io.github.kemurixd.lurk.platform.twitch.discovery.text
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Reads Twitch's live events. The device's clock is [ahead] of Twitch's. */
internal class TwitchEvents(
    private val ahead: Duration,
) {
    /** Null for one that changes nothing here, and for one that can't be read. */
    fun read(event: JsonObject): ChatEvent? {
        val data = event.obj("data") ?: return null
        return when (event.text("type")) {
            "POLL_CREATE", "POLL_UPDATE", "POLL_COMPLETE", "POLL_TERMINATE", "POLL_ARCHIVE" -> {
                data
                    .obj(
                        "poll",
                    )?.let(::poll)
            }

            "event-created", "event-updated" -> {
                data.obj("event")?.let(::prediction)
            }

            "hype-train-progression", "hype-train-level-up" -> {
                train(data)?.let(ChatEvent::TrainChanged)
            }

            "hype-train-end" -> {
                ChatEvent.TrainChanged(null)
            }

            "pin-message" -> {
                pin(data)
            }

            "update-message" -> {
                data.text("id")?.let { ChatEvent.PinChanged(it, lasts(data)) }
            }

            "unpin-message" -> {
                ChatEvent.Unpinned(data.text("id"))
            }

            else -> {
                null
            }
        }
    }

    private fun poll(poll: JsonObject): ChatEvent? =
        poll.text("poll_id")?.let { id ->
            val status = poll.text("status")
            val known =
                Poll(
                    id = id,
                    title = poll.text("title").orEmpty(),
                    choices =
                        poll.objects("choices").mapNotNull { choice ->
                            choice.text("choice_id")?.let {
                                PollChoice(it, choice.text("title").orEmpty(), votesOf(choice))
                            }
                        },
                    endsAt = after(poll.text("started_at"), poll.number("duration_seconds"), ahead),
                    isOver = status != ACTIVE,
                )
            ChatEvent.PollChanged(known.takeIf { !isPollGone(status) })
        }

    private fun prediction(event: JsonObject): ChatEvent? {
        val id = event.text("id") ?: return null
        return ChatEvent.PredictionChanged(
            Prediction(
                id = id,
                title = event.text("title").orEmpty(),
                outcomes =
                    event.objects("outcomes").mapNotNull { outcome ->
                        outcome.text("id")?.let {
                            PredictionOutcome(
                                id = it,
                                title = outcome.text("title").orEmpty(),
                                points = outcome.number("total_points") ?: 0,
                                people = outcome.number("total_users")?.toInt() ?: 0,
                            )
                        }
                    },
                endsAt = after(event.text("created_at"), event.number("prediction_window_seconds"), ahead),
                state = predictionState(event.text("status")),
                winner = event.text("winning_outcome_id"),
            ),
        )
    }

    /** The two events that tell of it have their details in different places. */
    private fun train(data: JsonObject): HypeTrain? {
        val train = data.obj("hype_train")
        val id = train?.text("id") ?: data.text("id")
        val progress = data.obj("progress")
        val level = progress?.obj("level")?.number("value")
        if (id == null || level == null) return null
        return HypeTrain(
            id = id,
            level = level.toInt(),
            points = progress.number("value") ?: 0,
            goal = progress.number("goal") ?: 0,
            endsAt = instantOrNull(train?.text("expiresAt") ?: data.text("expires_at"))?.plus(ahead),
        )
    }

    private fun pin(data: JsonObject): ChatEvent? {
        val message = data.obj("message")
        val pinned =
            message?.let {
                pinnedMessage(
                    message = it,
                    sender =
                        it.obj("sender")?.let { sender ->
                            personOf(sender, "display_name", "chat_color", "badges", "id")
                        },
                    sentAt = it.number("sent_at")?.let(Instant::fromEpochSeconds),
                    emoteOf = { piece -> piece.obj("emoticon")?.text("emoticonID") },
                )
            }
        val id = data.text("id")
        if (id == null || pinned == null) return null
        return ChatEvent.Pinned(pinned, id, data.obj("pinned_by")?.text("display_name"), lasts(message))
    }

    /** From the moment the event tells of; null without an end. */
    private fun lasts(pin: JsonObject): Duration? {
        val end = pin.number("ends_at")
        val now = pin.number("updated_at")
        return if (end == null || now == null) null else (end - now).seconds
    }
}

internal const val ACTIVE = "ACTIVE"

/** Twitch takes a poll away a minute after it has ended, or at once when it breaks its rules. */
internal fun isPollGone(status: String?): Boolean = status == "ARCHIVED" || status == "MODERATED" || status == "INVALID"

internal fun predictionState(status: String?): PredictionState =
    when (status) {
        ACTIVE -> PredictionState.OPEN

        // Pending means that the points are being given out.
        "RESOLVED", "RESOLVE_PENDING" -> PredictionState.RESOLVED

        "CANCELED", "CANCEL_PENDING" -> PredictionState.CANCELLED

        else -> PredictionState.LOCKED
    }

internal fun votesOf(choice: JsonObject): Int = choice.obj("votes")?.number("total")?.toInt() ?: 0

internal fun after(
    begin: String?,
    seconds: Long?,
    ahead: Duration,
): Instant? = seconds?.let { instantOrNull(begin)?.plus(it.seconds + ahead) }
