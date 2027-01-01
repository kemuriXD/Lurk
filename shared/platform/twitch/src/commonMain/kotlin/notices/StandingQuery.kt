package io.github.kemurixd.lurk.platform.twitch.notices

import io.github.kemurixd.lurk.chat.ChatEvent
import io.github.kemurixd.lurk.core.model.HypeTrain
import io.github.kemurixd.lurk.core.model.Poll
import io.github.kemurixd.lurk.core.model.PollChoice
import io.github.kemurixd.lurk.core.model.Prediction
import io.github.kemurixd.lurk.core.model.PredictionOutcome
import io.github.kemurixd.lurk.platform.twitch.assets.objects
import io.github.kemurixd.lurk.platform.twitch.discovery.instantOrNull
import io.github.kemurixd.lurk.platform.twitch.discovery.number
import io.github.kemurixd.lurk.platform.twitch.discovery.obj
import io.github.kemurixd.lurk.platform.twitch.discovery.requireObj
import io.github.kemurixd.lurk.platform.twitch.discovery.text
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Instant

internal const val STANDING_OPERATION = "ChatNotices"

private const val PREDICTION_FIELDS =
    "{ id title status createdAt predictionWindowSeconds outcomes { id title totalPoints totalUsers } " +
        "winningOutcome { id } }"

internal const val STANDING_QUERY =
    "query ChatNotices(\$id: ID!) { user(id: \$id) { " +
        "viewablePoll { id title status startedAt durationSeconds choices { id title votes { total } } } " +
        "channel { activePredictionEvents $PREDICTION_FIELDS lockedPredictionEvents $PREDICTION_FIELDS " +
        "hypeTrain { execution { id expiresAt endedAt progress { goal progression level { value } } } } " +
        "pinnedChatMessages(first: 1) { edges { node { id endsAt pinnedBy { displayName } pinnedMessage { id sentAt " +
        "content { text fragments { text content { __typename ... on Emote { id } } } } " +
        "sender { id login displayName chatColor displayBadges(channelID: \$id) { setID version } } } } } } } } }"

/** One event for each kind, also for those that don't stand. It is [now] at Twitch, and [ahead] of that here. */
internal fun readStanding(
    data: JsonObject,
    now: Instant,
    ahead: Duration,
): List<ChatEvent> {
    val user = data.requireObj("user")
    val channel = user.requireObj("channel")
    val predictions = channel.objects("activePredictionEvents") + channel.objects("lockedPredictionEvents")
    val pin =
        channel
            .obj("pinnedChatMessages")
            ?.objects("edges")
            ?.firstOrNull()
            ?.obj("node")
    return listOf(
        ChatEvent.PollChanged(user.obj("viewablePoll")?.let { pollOf(it, ahead) }),
        ChatEvent.PredictionChanged(predictions.firstNotNullOfOrNull { predictionOf(it, ahead) }),
        ChatEvent.TrainChanged(channel.obj("hypeTrain")?.obj("execution")?.let { trainOf(it, ahead) }),
        pin?.let { pinOf(it, now) } ?: ChatEvent.Unpinned(null),
    )
}

private fun pollOf(
    poll: JsonObject,
    ahead: Duration,
): Poll? {
    val status = poll.text("status")
    return poll.text("id")?.takeIf { !isPollGone(status) }?.let { id ->
        Poll(
            id = id,
            title = poll.text("title").orEmpty(),
            choices =
                poll.objects("choices").mapNotNull { choice ->
                    choice.text("id")?.let { PollChoice(it, choice.text("title").orEmpty(), votesOf(choice)) }
                },
            endsAt = after(poll.text("startedAt"), poll.number("durationSeconds"), ahead),
            isOver = status != ACTIVE,
        )
    }
}

private fun predictionOf(
    event: JsonObject,
    ahead: Duration,
): Prediction? =
    event.text("id")?.let { id ->
        Prediction(
            id = id,
            title = event.text("title").orEmpty(),
            outcomes =
                event.objects("outcomes").mapNotNull { outcome ->
                    outcome.text("id")?.let {
                        PredictionOutcome(
                            id = it,
                            title = outcome.text("title").orEmpty(),
                            points = outcome.number("totalPoints") ?: 0,
                            people = outcome.number("totalUsers")?.toInt() ?: 0,
                        )
                    }
                },
            endsAt = after(event.text("createdAt"), event.number("predictionWindowSeconds"), ahead),
            state = predictionState(event.text("status")),
            winner = event.obj("winningOutcome")?.text("id"),
        )
    }

private fun trainOf(
    train: JsonObject,
    ahead: Duration,
): HypeTrain? {
    val id = train.text("id")?.takeIf { train.text("endedAt") == null }
    val progress = train.obj("progress")
    val level = progress?.obj("level")?.number("value")
    if (id == null || level == null) return null
    return HypeTrain(
        id = id,
        level = level.toInt(),
        points = progress.number("progression") ?: 0,
        goal = progress.number("goal") ?: 0,
        endsAt = instantOrNull(train.text("expiresAt"))?.plus(ahead),
    )
}

private fun pinOf(
    pin: JsonObject,
    now: Instant,
): ChatEvent? {
    val id = pin.text("id")
    val message =
        pin.obj("pinnedMessage")?.let { message ->
            pinnedMessage(
                message = message,
                sender =
                    message.obj("sender")?.let { personOf(it, "displayName", "chatColor", "displayBadges", "setID") },
                sentAt = instantOrNull(message.text("sentAt")),
                emoteOf = { piece -> piece.obj("content")?.takeIf { it.text("__typename") == "Emote" }?.text("id") },
            )
        }
    if (id == null || message == null) return null
    return ChatEvent.Pinned(
        message = message,
        id = id,
        by = pin.obj("pinnedBy")?.text("displayName"),
        lasts = instantOrNull(pin.text("endsAt"))?.minus(now),
    )
}
