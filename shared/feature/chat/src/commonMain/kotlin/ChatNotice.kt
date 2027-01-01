package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.PredictionState
import kotlin.time.Instant

/**
 * Something that stands above the chat. [ChatIntent.Dismiss] with its [id] hides it on this device, and the next one
 * of its kind shows again. It leaves [ChatUiState.notices] by itself when it is over.
 */
sealed interface ChatNotice {
    val id: String

    /** What "Turn off this type" turns off, with a [ChatSettingsIntent.SetHighlight]. */
    val switch: ChatHighlight

    /** For the time left, on the device's clock. Null without an end, or when it isn't known. */
    val endsAt: Instant?

    /** [by] pinned the message of [row]. On Kick it can have been [paid] for instead. */
    data class Pin(
        override val id: String,
        val row: ChatRow,
        val by: String?,
        val paid: Boolean,
        override val endsAt: Instant?,
    ) : ChatNotice {
        override val switch get() = if (paid) ChatHighlight.KICKS else ChatHighlight.PINNED_MESSAGES
    }

    data class Poll(
        override val id: String,
        val title: String,
        val choices: List<ChatPollChoice>,
        val isOver: Boolean,
        override val endsAt: Instant?,
    ) : ChatNotice {
        override val switch get() = ChatHighlight.POLLS_AND_PREDICTIONS
    }

    /** Viewers bet points on what happens, until [endsAt]. */
    data class Prediction(
        override val id: String,
        val title: String,
        val outcomes: List<ChatOutcome>,
        val state: PredictionState,
        override val endsAt: Instant?,
    ) : ChatNotice {
        override val switch get() = ChatHighlight.POLLS_AND_PREDICTIONS
    }

    /** [percent] of the way to the next level. */
    data class HypeTrain(
        override val id: String,
        val level: Int,
        val percent: Int,
        override val endsAt: Instant?,
    ) : ChatNotice {
        override val switch get() = ChatHighlight.HYPE_TRAINS
    }
}

/**
 * [votes] and [percent] are null until the picture has reached them, because they could give away what comes. [won] is
 * for the one or more with the most votes, once the poll is over.
 */
data class ChatPollChoice(
    val id: String,
    val title: String,
    val votes: Int?,
    val percent: Int?,
    val won: Boolean = false,
)

/** [people] bet [points] on this, [percent] of all points. Null like the votes of a poll. */
data class ChatOutcome(
    val id: String,
    val title: String,
    val points: Long?,
    val people: Int?,
    val percent: Int?,
    val won: Boolean = false,
)
