package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.R
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.common.ui.theme.geist
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import kotlin.time.Instant

private val HeadText = geist(size = 14, FontWeight.Medium)
private val CardHeadText = geist(size = 14, FontWeight.SemiBold)
private val NoticeText = geist(size = 16, FontWeight.Normal)
private val AnswerText = geist(size = 15, FontWeight.Medium)
private val ShareText = geist(size = 15, FontWeight.SemiBold)
private val TrainColor = Color(0xFFA970FF)
private val FirstSide = Color(0xFF4FA8FF)
private val OtherSide = Color(0xFFFF7AA8)
private const val BAR_STRENGTH = 0.35f
private const val ANSWER_STRENGTH = 0.08f
private const val WHOLE = 100f

/**
 * Something that stands above the chat, on [fill]. [now] tells how much time is left. [actions] go at the end of its
 * first line.
 */
@Composable
fun ChatNoticeCard(
    notice: ChatNotice,
    now: () -> Instant,
    fill: Color,
    modifier: Modifier = Modifier,
    trainStrength: Float = 0.22f,
    isOpen: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    when (notice) {
        is ChatNotice.Pin -> {
            PinCard(notice, fill, isOpen, modifier, actions)
        }

        is ChatNotice.Poll -> {
            PollCard(notice, now, fill, isOpen, modifier, actions)
        }

        is ChatNotice.Prediction -> {
            PredictionCard(notice, now, fill, isOpen, modifier, actions)
        }

        is ChatNotice.HypeTrain -> {
            Card(TrainColor.copy(alpha = trainStrength), modifier, PaddingValues(12.dp), corner = 12) {
                val title = stringResource(R.string.chat_hype_train, notice.level)
                Head(R.drawable.ic_chat_train, title, TrainColor, isStrong = true, actions)
            }
        }
    }
}

@Composable
private fun PinCard(
    pin: ChatNotice.Pin,
    fill: Color,
    isOpen: Boolean,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) = Card(fill, modifier) {
    val by = pin.by
    val title = if (by == null) stringResource(R.string.chat_pinned) else stringResource(R.string.chat_pinned_by, by)
    Head(R.drawable.ic_chat_pin, title, actions = actions)
    Text(
        pin.row.words,
        color = Tokens.color.text,
        style = NoticeText,
        maxLines = if (isOpen) MOST_PIN_LINES else 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun PollCard(
    poll: ChatNotice.Poll,
    now: () -> Instant,
    fill: Color,
    isOpen: Boolean,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) = Card(fill, modifier) {
    Head(R.drawable.ic_chat_poll, pollTitle(poll, now), actions = actions)
    Text(poll.title, color = Tokens.color.text, style = NoticeText)
    val most = poll.choices.maxOfOrNull { it.percent ?: 0 } ?: 0
    if (isOpen) {
        poll.choices.forEach {
            val leads = it.won || (most > 0 && it.percent == most)
            Answer(it.title, it.percent, if (leads) Tokens.color.accent else Tokens.color.textQuiet)
        }
    }
}

@Composable
private fun PredictionCard(
    prediction: ChatNotice.Prediction,
    now: () -> Instant,
    fill: Color,
    isOpen: Boolean,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) = Card(fill, modifier) {
    Head(R.drawable.ic_chat_poll, predictionTitle(prediction, now), actions = actions)
    Text(prediction.title, color = Tokens.color.text, style = NoticeText)
    if (isOpen) {
        prediction.outcomes.forEachIndexed { index, outcome ->
            Answer(outcome.title, outcome.percent, if (index == 0) FirstSide else OtherSide)
        }
    }
}

private const val MOST_PIN_LINES = 5

/** 7TV has trouble. [message] is what it says about that itself, if anything. */
@Composable
fun SevenTvCard(
    message: String?,
    fill: Color,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) = Card(fill, modifier, PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
    Head(R.drawable.ic_chat_smile, stringResource(R.string.not_responding, "7TV"), actions = actions)
    if (message != null) Text(message, color = Tokens.color.text, style = NoticeText)
}

@Composable
private fun Card(
    fill: Color,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 14.dp),
    corner: Int = 16,
    content: @Composable () -> Unit,
) = Column(
    modifier
        .fillMaxWidth()
        .background(fill, RoundedCornerShape(corner.dp))
        .semantics(mergeDescendants = true) {}
        .padding(padding),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

@Composable
private fun Head(
    @DrawableRes icon: Int,
    title: String,
    color: Color = Tokens.color.textQuiet,
    isStrong: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp), tint = color)
    Text(title, Modifier.weight(1f), color = color, style = if (isStrong) CardHeadText else HeadText)
    actions()
}

/** What can be chosen, with a bar for its share if that is known. */
@Composable
private fun Answer(
    title: String,
    percent: Int?,
    color: Color,
) = Box(
    Modifier
        .fillMaxWidth()
        .height(40.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(Color.White.copy(alpha = ANSWER_STRENGTH)),
) {
    if (percent != null) {
        val share = (percent / WHOLE).coerceIn(0f, 1f)
        Box(Modifier.fillMaxHeight().fillMaxWidth(share).background(color.copy(alpha = BAR_STRENGTH)))
    }
    Row(
        Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            Modifier.weight(1f),
            color = Tokens.color.text,
            style = AnswerText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (percent != null) {
            Text(stringResource(R.string.chat_percent, percent), color = Tokens.color.text, style = ShareText)
        }
    }
}
