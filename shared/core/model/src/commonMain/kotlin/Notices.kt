package io.github.kemurixd.lurk.core.model

import kotlin.time.Instant

/** A question the streamer asks, with what has been voted so far. Lurk shows it; it can't vote. */
data class Poll(
    val id: String,
    val title: String,
    val choices: List<PollChoice>,
    val endsAt: Instant?,
    val isOver: Boolean = false,
) {
    /** [PollChoice.votes] is null while they are kept back. */
    fun withoutResults() = copy(choices = choices.map { it.copy(votes = null) }, isOver = false)
}

data class PollChoice(
    val id: String,
    val title: String,
    val votes: Int?,
)

/** Viewers bet the points of the channel on what will happen. [endsAt] is when the last bet can be made. */
data class Prediction(
    val id: String,
    val title: String,
    val outcomes: List<PredictionOutcome>,
    val endsAt: Instant?,
    val state: PredictionState = PredictionState.OPEN,
    /** The [PredictionOutcome.id] of what happened, once that is known. */
    val winner: String? = null,
) {
    fun withoutResults() =
        copy(
            outcomes = outcomes.map { it.copy(points = null, people = null) },
            state = PredictionState.OPEN,
            winner = null,
        )
}

data class PredictionOutcome(
    val id: String,
    val title: String,
    val points: Long?,
    val people: Int?,
)

enum class PredictionState {
    OPEN,

    /** Nobody can bet any more, and what happens isn't known yet. */
    LOCKED,
    RESOLVED,

    /** Everybody gets their points back. */
    CANCELLED,
}

/** Twitch counts subs and Bits together for a while. [points] of [goal] are there for the next level. */
data class HypeTrain(
    val id: String,
    val level: Int,
    val points: Long,
    val goal: Long,
    /** It ends then unless it reaches the next level before. */
    val endsAt: Instant?,
)
