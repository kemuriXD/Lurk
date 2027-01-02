package io.github.kemurixd.lurk.android.tv.watch

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.R
import io.github.kemurixd.lurk.android.tv.TvMove
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatWidth
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val ARROW = 40f
private const val GAP = 10f
private const val HALF = 2f
private const val EDGE = 3f
private const val ARROW_STRENGTH = 0.8f

/** A line around chat while the arrows move it or change its size, and what they do. */
@Composable
internal fun ChatPlacing(
    settings: ChatSettings,
    page: ChatPage,
    modifier: Modifier = Modifier,
) = Box(modifier.fillMaxSize()) {
    val chat = settings.frame()
    val accent = Tokens.dark.accent
    if (settings.docked) {
        Box(Modifier.at(ChatFrame(chat.x - EDGE / HALF, 0f, EDGE, chat.height)).background(accent))
    } else {
        Box(Modifier.at(chat).border(2.5.dp, accent, BoxShape))
    }
    TvMove.entries.forEach { way ->
        // An arrow that does nothing more isn't there.
        if (settings.step(page, way) != null) settings.arrowAt(page, way, chat)?.let { Arrow(way, it) }
    }
    val start = if (settings.isOnLeft) Modifier.align(Alignment.BottomEnd) else Modifier.align(Alignment.BottomStart)
    Hint(settings.hint(page), start.padding(24.dp))
}

/** Beside the edge that moves. Chat that is docked has both beside its only one. */
private fun ChatSettings.arrowAt(
    page: ChatPage,
    way: TvMove,
    chat: ChatFrame,
): ChatFrame? {
    val middle = chat.x + (chat.width - ARROW) / HALF
    val centre = chat.y + (chat.height - ARROW) / HALF
    val before = chat.x - GAP - ARROW
    val isFree = page == ChatPage.MOVE
    val hasBoth = docked && step(page, TvMove.RIGHT) != null
    val (x, y) =
        when (way) {
            TvMove.UP -> {
                (middle to chat.y - GAP - ARROW).takeIf { isFree || !growsDown }
            }

            TvMove.DOWN -> {
                (middle to chat.bottom + GAP).takeIf { isFree || growsDown }
            }

            TvMove.LEFT -> {
                (before - (if (hasBoth) ARROW + GAP / HALF else 0f) to centre).takeIf { isFree || !isOnLeft }
            }

            TvMove.RIGHT -> {
                ((if (docked) before else chat.right + GAP) to centre).takeIf {
                    isFree || docked || isOnLeft
                }
            }
        } ?: return null
    return ChatFrame(x, y, ARROW, ARROW)
}

@get:DrawableRes
private val TvMove.icon: Int
    get() =
        when (this) {
            TvMove.UP -> CommonR.drawable.ic_chat_up
            TvMove.DOWN -> CommonR.drawable.ic_chat_down
            TvMove.LEFT -> CommonR.drawable.ic_chat_left
            TvMove.RIGHT -> CommonR.drawable.ic_chat_right
        }

@Composable
private fun Arrow(
    way: TvMove,
    at: ChatFrame,
) = Box(
    Modifier.at(at).testTag("arrow $way").background(Tokens.dark.background.copy(alpha = ARROW_STRENGTH), CircleShape),
    Alignment.Center,
) { Icon(painterResource(way.icon), contentDescription = null, Modifier.size(20.dp), tint = Tokens.dark.accent) }

/** What is being changed, and then what each key does. */
@Composable
private fun ChatSettings.hint(page: ChatPage): List<String> {
    val done = stringResource(R.string.tv_chat_done)
    val wider = stringResource(R.string.tv_chat_wider)
    return when {
        page == ChatPage.MOVE -> {
            listOf(stringResource(R.string.tv_chat_move), stringResource(R.string.tv_chat_move_ok), done)
        }

        docked -> {
            listOf(stringResource(dockedWidth.said), wider, done)
        }

        else -> {
            val count = pluralStringResource(R.plurals.tv_chat_count, messagesShown, messagesShown)
            listOf(count, stringResource(R.string.tv_chat_taller), wider, done)
        }
    }
}

private val ChatWidth.said: Int
    get() =
        when (this) {
            ChatWidth.NARROW -> R.string.tv_chat_width_narrow
            ChatWidth.MEDIUM -> R.string.tv_chat_width_medium
            ChatWidth.WIDE -> R.string.tv_chat_width_wide
        }

@Composable
private fun Hint(
    lines: List<String>,
    modifier: Modifier = Modifier,
) = Column(
    // Nobody presses anything for it to change, so it is read out by itself.
    modifier
        .background(PanelGround, BoxShape)
        .padding(horizontal = 20.dp, vertical = 18.dp)
        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    verticalArrangement = Arrangement.spacedBy(9.dp),
) {
    Text(lines.first(), color = Tokens.color.onVideo, style = TextTokens.Tv.section, maxLines = 1)
    lines.drop(1).forEach { Text(it, color = Tokens.color.onVideoQuiet, style = ChatText.line, maxLines = 1) }
}
