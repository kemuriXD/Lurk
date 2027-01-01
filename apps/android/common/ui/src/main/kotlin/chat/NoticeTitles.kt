package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import io.github.kemurixd.lurk.android.common.ui.R
import io.github.kemurixd.lurk.core.model.PredictionState
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@Composable
internal fun pollTitle(
    poll: ChatNotice.Poll,
    now: () -> Instant,
): String {
    val left = timeLeft(poll.endsAt.takeUnless { poll.isOver }, now)
    return when {
        poll.isOver -> stringResource(R.string.chat_poll_over)
        left == null -> stringResource(R.string.chat_poll)
        else -> stringResource(R.string.chat_poll_left, left)
    }
}

@Composable
internal fun predictionTitle(
    prediction: ChatNotice.Prediction,
    now: () -> Instant,
): String {
    val isOpen = prediction.state == PredictionState.OPEN
    val left = timeLeft(prediction.endsAt.takeIf { isOpen }, now)
    return when (prediction.state) {
        PredictionState.OPEN -> {
            if (left == null) {
                stringResource(R.string.chat_prediction)
            } else {
                stringResource(R.string.chat_prediction_left, left)
            }
        }

        PredictionState.LOCKED -> {
            stringResource(R.string.chat_prediction_locked)
        }

        PredictionState.RESOLVED -> {
            stringResource(R.string.chat_prediction_over)
        }

        PredictionState.CANCELLED -> {
            stringResource(R.string.chat_prediction_cancelled)
        }
    }
}

@Composable
internal fun trainTitle(
    train: ChatNotice.HypeTrain,
    now: () -> Instant,
): String {
    val left = timeLeft(train.endsAt, now)
    return if (left == null) stringResource(R.string.chat_train) else stringResource(R.string.chat_train_left, left)
}

/** Counts down to [end] once a second. Null without an end, and once it has passed. */
@Composable
private fun timeLeft(
    end: Instant?,
    now: () -> Instant,
): String? {
    val clock by rememberUpdatedState(now)
    val left by produceState(end?.let { it - now() }, end) {
        while (end != null) {
            val rest = end - clock()
            value = rest
            if (rest <= Duration.ZERO) break
            // To when the number changes.
            delay((rest.inWholeMilliseconds % 1.seconds.inWholeMilliseconds + 1).milliseconds)
        }
    }
    return left?.takeIf { it > Duration.ZERO }?.let(::minutesAndSeconds)
}

internal fun minutesAndSeconds(time: Duration): String =
    time.coerceAtLeast(Duration.ZERO).toComponents { minutes, seconds, _ -> "%d:%02d".format(minutes, seconds) }
