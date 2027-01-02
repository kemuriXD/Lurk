package io.github.kemurixd.lurk.android.phone.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.chat.ChatLine
import io.github.kemurixd.lurk.android.common.ui.chat.ChatLines
import io.github.kemurixd.lurk.android.common.ui.chat.ChatNoticeCard
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.chat.EmotePicture
import io.github.kemurixd.lurk.android.common.ui.chat.NoticeLook
import io.github.kemurixd.lurk.android.common.ui.chat.label
import io.github.kemurixd.lurk.android.common.ui.chat.words
import io.github.kemurixd.lurk.android.common.ui.notYet
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatSettingsIntent
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private val Between = Arrangement.spacedBy(4.dp)

/** What can be done about the message that is held. */
@Composable
internal fun LinePage(
    page: ChatPage.Line,
    platform: Platform?,
    panels: ChatPanels,
    lines: ChatLines,
    size: PanelSize,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier, Between) {
        Box(
            Modifier
                .padding(top = if (size.isSideways) 4.dp else 12.dp, bottom = 6.dp)
                .fillMaxWidth()
                // A long one is scrolled, so that what can be done stays in reach.
                .heightIn(max = MOST_OF_A_LINE)
                .background(Tokens.color.surfaceHigh, RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) { ChatLine(page.row, lines, onTap = panels::onTapInside) }
        Option(
            CommonR.drawable.ic_chat_reply,
            stringResource(R.string.chat_line_reply),
            size.option,
            {},
            Modifier.notYet(),
        )
        Option(CommonR.drawable.ic_chat_copy, stringResource(R.string.chat_line_copy), size.option, {
            context.copy(page.row.words.trim())
            panels.close()
        })
        val author = page.row.author ?: return@Column
        Option(
            CommonR.drawable.ic_person,
            stringResource(R.string.chat_person_about, author.name),
            size.option,
            { panels.open(ChatPage.Person(author)) },
        )
        Option(
            CommonR.drawable.ic_chat_eyeoff,
            stringResource(R.string.chat_person_hide_all, author.name),
            size.option,
            { panels.hide(author, platform) },
        )
    }
}

private val MOST_OF_A_LINE = 160.dp

private fun Context.copy(text: String) =
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))

/** What can be done about a notice that is held, in chat or above it. */
@Composable
internal fun NoticePage(
    page: ChatPage.Notice,
    now: () -> Instant,
    panels: ChatPanels,
    lines: ChatLines,
    size: PanelSize,
    modifier: Modifier = Modifier,
) = Column(modifier, Between) {
    Box(Modifier.padding(top = if (size.isSideways) 4.dp else 12.dp, bottom = 6.dp)) {
        page.row?.let { ChatLine(it, lines, onTap = panels::onTapInside) }
        page.card?.let { ChatNoticeCard(it, now, NoticeLook.overLines(Tokens.color.surfaceHigh), isOpen = false) }
    }
    Option(
        CommonR.drawable.ic_chat_close,
        stringResource(CommonR.string.chat_notice_dismiss),
        size.option,
        { panels.dismiss(page.id, page.card) },
    )
    Option(
        CommonR.drawable.ic_chat_eyeoff,
        stringResource(R.string.chat_notice_turn_off, nameIn(page.highlight)),
        size.option,
        {
            panels.onIntent(ChatSettingsIntent.SetHighlight(page.highlight, on = false))
            panels.close()
        },
    )
    Option(
        CommonR.drawable.ic_chat_star,
        stringResource(R.string.chat_notice_all),
        size.option,
        { panels.open(ChatPage.Highlights) },
    ) { Onwards() }
}

/** As it is written in the middle of a sentence: these two are names. */
@Composable
private fun nameIn(highlight: ChatHighlight): String {
    val name = stringResource(highlight.label)
    val isName = highlight == ChatHighlight.HYPE_TRAINS || highlight == ChatHighlight.KICKS
    return if (isName) name else name.replaceFirstChar(Char::lowercase)
}

/** An emote that was tapped, large, with its name and where it comes from. */
@Composable
internal fun EmotePage(
    emote: ChatPiece.Emote,
    channel: String?,
    panels: ChatPanels,
    lines: ChatLines,
    size: PanelSize,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier, Between) {
        Column(
            Modifier.fillMaxWidth().padding(top = if (size.isSideways) 8.dp else 22.dp, bottom = 18.dp),
            Arrangement.spacedBy(5.dp),
            Alignment.CenterHorizontally,
        ) {
            EmotePicture(emote, lines, Modifier.padding(bottom = 9.dp))
            Text(emote.name, color = Tokens.color.text, style = ChatText.title, textAlign = TextAlign.Center)
            Text(
                sourceOf(emote, channel),
                color = Tokens.color.textQuiet,
                style = ChatText.quiet,
                textAlign = TextAlign.Center,
            )
        }
        Option(CommonR.drawable.ic_chat_copy, stringResource(R.string.chat_emote_copy), size.option, {
            context.copy(emote.name)
            panels.close()
        })
        val site = emote.site ?: return@Column
        Option(
            CommonR.drawable.ic_chat_ext,
            stringResource(R.string.chat_emote_open, emote.provider.label),
            size.option,
            { panels.onLink(site) },
        )
    }
}

@Composable
private fun sourceOf(
    emote: ChatPiece.Emote,
    channel: String?,
): String {
    val provider = emote.provider.label
    return when {
        emote.scope == EmoteScope.PERSONAL -> stringResource(R.string.chat_emote_personal, provider)
        emote.scope == EmoteScope.GLOBAL || channel == null -> stringResource(R.string.chat_emote_global, provider)
        else -> stringResource(R.string.chat_emote_channel, provider, channel)
    }
}

private val EmoteProvider.label: String
    get() =
        when (this) {
            EmoteProvider.TWITCH -> "Twitch"
            EmoteProvider.KICK -> "Kick"
            EmoteProvider.SEVENTV -> "7TV"
            EmoteProvider.BTTV -> "BTTV"
            EmoteProvider.FFZ -> "FFZ"
        }

/** Its own page. Twitch and Kick have none for theirs. */
private val ChatPiece.Emote.site: String?
    get() =
        when (provider) {
            EmoteProvider.SEVENTV -> "https://7tv.app/emotes/$id"
            EmoteProvider.BTTV -> "https://betterttv.com/emotes/$id"
            EmoteProvider.FFZ -> "https://www.frankerfacez.com/emoticon/$id"
            EmoteProvider.TWITCH, EmoteProvider.KICK -> null
        }
