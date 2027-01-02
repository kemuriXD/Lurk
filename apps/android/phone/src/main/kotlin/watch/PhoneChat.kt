package io.github.kemurixd.lurk.android.phone.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.chat.ChatList
import io.github.kemurixd.lurk.android.common.ui.chat.ChatListState
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.chat.QuietChat
import io.github.kemurixd.lurk.android.common.ui.chat.ReconnectingPill
import io.github.kemurixd.lurk.android.common.ui.chat.chatStyle
import io.github.kemurixd.lurk.android.common.ui.chat.rememberChatListState
import io.github.kemurixd.lurk.android.common.ui.notYet
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.android.phone.chat.ChatPage
import io.github.kemurixd.lurk.android.phone.chat.ChatPanels
import io.github.kemurixd.lurk.android.phone.chat.NoteBar
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.feature.chat.ChatConnection
import io.github.kemurixd.lurk.feature.chat.ChatRules
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val LINE_GAP = 15

/** Chat as it is laid out in its place on a phone: under the picture, or with [ChatRoom] beside or over it. */
@Composable
internal fun PhoneChat(
    state: ChatUiState,
    settings: ChatSettings,
    panels: ChatPanels,
    now: () -> Instant,
    modifier: Modifier = Modifier,
    list: ChatListState = rememberChatListState(),
    room: ChatRoom = ChatRoom.Under,
) {
    val trouble = state.emotes.sevenTvTrouble
    // Only until the next time 7TV has trouble, so the app needn't remember it.
    var isPutAway by remember(trouble == null) { mutableStateOf(false) }
    val shownTrouble = trouble.takeUnless { isPutAway }
    val hasCards = state.notices.isNotEmpty() || shownTrouble != null
    Column(modifier) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            ChatList(
                state.rows,
                chatStyle(settings, LINE_GAP, room.cardStrength, Tokens.color == Tokens.light, canBeTapped = true),
                Modifier.fillMaxSize().then(
                    if (hasCards) Modifier.notAbove(room.noticeTop + BEHIND_CARD) else Modifier,
                ),
                list,
                padding = PaddingValues(start = room.start, top = 12.dp, end = room.end, bottom = room.bottom),
                onTap = panels::onTap,
            )
            if (state.rows.isEmpty()) Empty(state.connection, room)
            AtTheEnd(
                state.connection,
                list,
                Modifier.align(Alignment.BottomCenter).padding(start = room.start, end = room.end, bottom = 12.dp),
            )
            PhoneNotices(
                state.notices,
                shownTrouble,
                { isPutAway = true },
                panels,
                now,
                Modifier.padding(room.start, room.noticeTop, room.end),
            )
            if (room == ChatRoom.Under) NoteBar(panels, Modifier.padding(room.start, 12.dp, room.end))
        }
        Rules(state.rules, room)
        if (room.composer != null) Composer(room, room.composer) { panels.open(ChatPage.Settings) }
    }
}

/** Somewhere behind the first card, past its round corners. */
private val BEHIND_CARD = 24.dp

/** Leaves out the pieces of lines that would show between the top and the first card. */
private fun Modifier.notAbove(top: Dp): Modifier =
    drawWithContent { clipRect(top = top.toPx()) { this@drawWithContent.drawContent() } }

/** What lies over the last lines. That chat is gone is more important than what is new in it. */
@Composable
private fun AtTheEnd(
    connection: ChatConnection,
    list: ChatListState,
    modifier: Modifier = Modifier,
) {
    when {
        connection == ChatConnection.RECONNECTING -> ReconnectingPill(modifier.casting(CircleShape), above = 11.dp)
        !list.isAtEnd && list.unseen > 0 -> NewMessages(list.unseen, list::goToEnd, modifier)
    }
}

@Composable
private fun NewMessages(
    count: Int,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
) = Row(
    modifier
        .casting(CircleShape)
        .clip(CircleShape)
        .background(Tokens.color.text)
        .clickable(onClick = onPress)
        .padding(start = 14.dp, top = 11.dp, end = 18.dp, bottom = 11.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val color = Tokens.color.background
    Icon(painterResource(R.drawable.ic_arrow_down), contentDescription = null, Modifier.size(20.dp), tint = color)
    Text(
        pluralStringResource(R.plurals.chat_new_messages, count, count),
        color = color,
        style = ChatText.pill,
        maxLines = 1,
    )
}

@Composable
private fun BoxScope.Empty(
    connection: ChatConnection,
    room: ChatRoom,
) {
    when (connection) {
        // It goes on trying to join when it can't.
        ChatConnection.JOINING, ChatConnection.CANT_CONNECT -> {
            Row(
                Modifier.align(Alignment.BottomStart).padding(start = room.start, end = room.end, bottom = room.bottom),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val icon = painterResource(CommonR.drawable.ic_chat_sync)
                Icon(icon, contentDescription = null, Modifier.size(16.dp), tint = Tokens.color.accent)
                Text(
                    stringResource(CommonR.string.chat_joining),
                    color = Tokens.color.textQuiet,
                    style = ChatText.quiet,
                )
            }
        }

        ChatConnection.CONNECTED -> {
            QuietChat(
                painterResource(R.drawable.ic_chat),
                Tokens.color.textQuiet,
                Modifier.align(Alignment.Center).padding(start = room.start, end = room.end),
                iconColor = Tokens.color.textQuiet,
                width = 320.dp,
            )
        }

        ChatConnection.NONE, ChatConnection.RECONNECTING -> {
            Unit
        }
    }
}

/** Who may write at the moment, if not everybody. */
@Composable
private fun Rules(
    rules: ChatRules,
    room: ChatRoom,
) {
    val parts =
        listOfNotNull(
            stringResource(R.string.chat_rule_emotes).takeIf { rules.emotesOnly },
            stringResource(R.string.chat_rule_subscribers).takeIf { rules.subscribersOnly },
            stringResource(R.string.chat_rule_followers).takeIf { rules.followersOnlyMinutes != null },
            stringResource(R.string.chat_rule_slow, rules.slowSeconds).takeIf { rules.slowSeconds > 0 },
        )
    if (parts.isEmpty()) return
    Row(
        Modifier.padding(start = room.start + 4.dp, top = 9.dp, end = room.end, bottom = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = Tokens.color.onVideoQuiet.takeIf { Tokens.color == Tokens.dark } ?: Tokens.color.textQuiet
        Icon(
            painterResource(CommonR.drawable.ic_chat_people),
            null,
            Modifier.size(16.dp),
            tint = Tokens.color.textQuiet,
        )
        Text(
            parts.joinToString().replaceFirstChar(Char::uppercase),
            color = color,
            style = ChatText.small,
        )
    }
}

/** Where messages are written, which has nothing behind it yet, and the way to what can be set. */
@Composable
private fun Composer(
    room: ChatRoom,
    shape: ComposerShape,
    onSettings: () -> Unit,
) {
    Row(
        Modifier
            .windowInsetsPadding(shape.below.only(WindowInsetsSides.Bottom))
            .padding(start = room.start, top = shape.top, end = room.end, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(shape.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = shape.height)
                .notYet()
                .background(Tokens.color.surface, CircleShape)
                .padding(horizontal = shape.inside, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(stringResource(R.string.chat_sign_in), color = Tokens.color.textQuiet, style = ChatText.line)
        }
        val settings = stringResource(CommonR.string.chat_settings)
        Box(
            Modifier
                .size(shape.height)
                .clip(CircleShape)
                .background(Tokens.color.surface)
                .clickable(role = Role.Button, onClick = onSettings)
                .semantics { contentDescription = settings },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(CommonR.drawable.ic_chat_more), null, Modifier.size(22.dp), tint = Tokens.color.text)
        }
    }
}
