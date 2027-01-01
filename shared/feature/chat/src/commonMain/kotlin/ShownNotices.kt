package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ChatItem
import io.github.kemurixd.lurk.chat.Pin
import io.github.kemurixd.lurk.chat.StandingNotices
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.HypeTrain
import io.github.kemurixd.lurk.core.model.Poll
import io.github.kemurixd.lurk.core.model.Prediction
import io.github.kemurixd.lurk.core.model.PredictionState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val PERCENT = 100

/** Takes away what is over. Twitch does that only for polls, a minute after they ended. */
internal class EndingNotices(
    private val clock: Clock,
) {
    /** When the poll and the prediction were first seen to be over, by ID. */
    private var over: Map<String, Instant> = emptyMap()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun of(standing: Flow<StandingNotices>): Flow<StandingNotices> =
        standing
            .distinctUntilChanged()
            .transformLatest { all ->
                noteWhatIsOver(all)
                while (true) {
                    val now = clock.now()
                    val left = all.without(now)
                    emit(left)
                    val next = left.ends().minOrNull() ?: break
                    // The device's clock can be set, and waiting can stand still while it sleeps.
                    delay((next - now).coerceIn(1.seconds, 1.minutes))
                }
            }.distinctUntilChanged()

    private fun noteWhatIsOver(all: StandingNotices) {
        val ids = listOfNotNull(all.poll?.takeIf { it.isOver }?.id, all.prediction?.takeIf { it.isOver() }?.id)
        over = ids.associateWith { over[it] ?: clock.now() }
    }

    private fun StandingNotices.without(now: Instant) =
        StandingNotices(
            pin = pin?.takeIf { it.endsAt.isAfter(now) },
            paid = paid.filter { it.endsAt.isAfter(now) },
            poll = poll?.takeIf { endOf(it.id).isAfter(now) },
            prediction = prediction?.takeIf { endOf(it.id).isAfter(now) },
            train = train?.takeIf { it.lastsUntil().isAfter(now) },
        )

    private fun StandingNotices.ends(): List<Instant> =
        listOfNotNull(pin?.endsAt, poll?.let { endOf(it.id) }, prediction?.let { endOf(it.id) }, train?.lastsUntil()) +
            paid.mapNotNull { it.endsAt }

    /** What came out stays readable for a minute. */
    private fun endOf(id: String): Instant? = over[id]?.plus(1.minutes)

    /** A level reached in the last second is heard of a moment later. */
    private fun HypeTrain.lastsUntil(): Instant? = endsAt?.plus(5.seconds)

    private fun Instant?.isAfter(now: Instant) = this == null || this > now
}

private fun Prediction.isOver() = state == PredictionState.RESOLVED || state == PredictionState.CANCELLED

/** Those that are to be seen, in a fixed order. [rowOf] draws the message of a pin. */
internal fun StandingNotices.toShow(
    turnedOn: Set<ChatHighlight>,
    dismissed: Set<String>,
    rowOf: (ChatItem) -> ChatRow?,
): List<ChatNotice> {
    val all =
        buildList {
            pin?.toNotice(paid = false, rowOf)?.let(::add)
            paid.forEach { pin -> pin.toNotice(paid = true, rowOf)?.let(::add) }
            poll?.let { add(it.toNotice()) }
            prediction?.let { add(it.toNotice()) }
            train?.let { add(it.toNotice()) }
        }
    return all.filter { it.switch in turnedOn && it.id !in dismissed }
}

/** Its own kind of ID: on Kick the message it shows has the same one. */
private fun Pin.toNotice(
    paid: Boolean,
    rowOf: (ChatItem) -> ChatRow?,
): ChatNotice.Pin? = rowOf(item)?.let { ChatNotice.Pin("pin:$id", it, by, paid, endsAt) }

private fun Poll.toNotice(): ChatNotice.Poll {
    val all = choices.sumOf { it.votes?.toLong() ?: 0 }
    val most = choices.maxOfOrNull { it.votes ?: 0 } ?: 0
    return ChatNotice.Poll(
        id = id,
        title = title,
        choices =
            choices.map {
                ChatPollChoice(
                    id = it.id,
                    title = it.title,
                    votes = it.votes,
                    percent = it.votes?.toLong()?.percentOf(all),
                    won = isOver && most > 0 && it.votes == most,
                )
            },
        isOver = isOver,
        endsAt = endsAt,
    )
}

private fun Prediction.toNotice(): ChatNotice.Prediction {
    val all = outcomes.sumOf { it.points ?: 0 }
    return ChatNotice.Prediction(
        id = id,
        title = title,
        outcomes =
            outcomes.map {
                ChatOutcome(it.id, it.title, it.points, it.people, it.points?.percentOf(all), won = it.id == winner)
            },
        state = state,
        endsAt = endsAt,
    )
}

private fun HypeTrain.toNotice() = ChatNotice.HypeTrain(id, level, points.percentOf(goal).coerceIn(0, PERCENT), endsAt)

private fun Long.percentOf(all: Long): Int = if (all <= 0) 0 else (toDouble() * PERCENT / all).roundToInt()
