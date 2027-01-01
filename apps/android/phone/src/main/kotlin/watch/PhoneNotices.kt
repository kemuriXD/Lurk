package io.github.kemurixd.lurk.android.phone.watch

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.chat.ChatNoticeCard
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.chat.NoticeLook
import io.github.kemurixd.lurk.android.common.ui.chat.SevenTvCard
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** They never cover more of the chat than this. More than fits is scrolled. */
private const val MOST_OF_CHAT = 0.75f
private val CardShape = RoundedCornerShape(16.dp)

/** The shadow of what lies over the lines of chat. */
internal fun Modifier.casting(shape: Shape): Modifier =
    dropShadow(shape, Shadow(radius = 7.dp, color = Color.Black.copy(alpha = 0.35f), offset = DpOffset(0.dp, 4.dp)))

/** What stands above the chat, over its oldest lines. Each can be put away. */
@Composable
internal fun PhoneNotices(
    state: ChatUiState,
    onIntent: (ChatIntent) -> Unit,
    now: () -> Instant,
    modifier: Modifier = Modifier,
) {
    val trouble = state.emotes.sevenTvTrouble
    // Only until the next time 7TV has trouble, so the app needn't remember it.
    var isPutAway by remember(trouble == null) { mutableStateOf(false) }
    if (state.notices.isEmpty() && (trouble == null || isPutAway)) return
    val look = NoticeLook.overLines(Tokens.color.surfaceHigh)
    BoxWithConstraints(modifier) {
        Column(
            Modifier
                .heightIn(
                    max = maxHeight * MOST_OF_CHAT,
                ).verticalScroll(rememberScrollState())
                .padding(bottom = 12.dp)
                // Or pieces of lines show between two cards.
                .background(Tokens.color.background, CardShape),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (trouble != null && !isPutAway) {
                val title = stringResource(R.string.chat_seven_tv_trying)
                SevenTvCard(trouble.message, title, look, Modifier.casting(CardShape)) {
                    Reload { onIntent(ChatIntent.ReloadEmotes) }
                    Press(CommonR.drawable.ic_chat_close, R.string.chat_notice_hide) { isPutAway = true }
                }
            }
            state.notices.forEach { notice ->
                key(notice.id) { Notice(notice, now, look) { onIntent(ChatIntent.Dismiss(notice.id)) } }
            }
        }
    }
}

@Composable
private fun Notice(
    notice: ChatNotice,
    now: () -> Instant,
    look: NoticeLook,
    onDismiss: () -> Unit,
) {
    // A pinned message can be long, and stands there for hours. The others are soon over.
    var isOpen by rememberSaveable { mutableStateOf(notice !is ChatNotice.Pin) }
    ChatNoticeCard(notice, now, look, Modifier.casting(CardShape), isOpen) {
        if (notice !is ChatNotice.HypeTrain) {
            if (isOpen) {
                Press(CommonR.drawable.ic_chat_up, R.string.chat_notice_close) { isOpen = false }
            } else {
                Press(CommonR.drawable.ic_chat_down, R.string.chat_notice_open) { isOpen = true }
            }
        }
        Press(CommonR.drawable.ic_chat_close, R.string.chat_notice_hide, onDismiss)
    }
}

@Composable
private fun Reload(onPress: () -> Unit) =
    Text(
        stringResource(R.string.chat_reload),
        Modifier.clickable(role = Role.Button, onClick = onPress),
        color = Tokens.color.accent,
        style = ChatText.strong,
    )

@Composable
private fun Press(
    @DrawableRes icon: Int,
    @StringRes name: Int,
    onPress: () -> Unit,
) = Icon(
    painterResource(icon),
    stringResource(name),
    Modifier
        .size(20.dp)
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(bounded = false, radius = 20.dp),
            role = Role.Button,
            onClick = onPress,
        ),
    tint = Tokens.color.textQuiet,
)
