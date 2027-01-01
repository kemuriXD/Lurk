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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.feature.chat.ChatConnection
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.chat.ChatRules
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private val SIDE = SpaceTokens.Phone.margin
private const val LINE_GAP = 15
private const val CARD_STRENGTH = 0.15f

/** Chat under the picture of an upright phone. */
@Composable
internal fun PhoneChat(
    state: ChatUiState,
    settings: ChatSettings,
    onIntent: (ChatIntent) -> Unit,
    now: () -> Instant,
    modifier: Modifier = Modifier,
    list: ChatListState = rememberChatListState(),
) {
    Column(modifier) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            val links = LocalUriHandler.current
            ChatList(
                state.rows,
                chatStyle(settings, LINE_GAP, CARD_STRENGTH, Tokens.color == Tokens.light, canBeTapped = true),
                Modifier.fillMaxSize(),
                list,
                padding = PaddingValues(start = SIDE, top = 12.dp, end = SIDE, bottom = 16.dp),
                // Nothing on this phone may be able to open it.
                onLink = { link -> if (link.isOfTheWeb) runCatching { links.openUri(link) } },
            )
            if (state.rows.isEmpty()) Empty(state.connection)
            AtTheEnd(state.connection, list, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
            PhoneNotices(state, onIntent, now, Modifier.padding(start = SIDE, top = 8.dp, end = SIDE))
        }
        Rules(state.rules)
        Composer()
    }
}

private val String.isOfTheWeb: Boolean get() = startsWith("https://", true) || startsWith("http://", true)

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
private fun BoxScope.Empty(connection: ChatConnection) {
    when (connection) {
        // It goes on trying to join when it can't.
        ChatConnection.JOINING, ChatConnection.CANT_CONNECT -> {
            Row(
                Modifier.align(Alignment.BottomStart).padding(start = SIDE, end = SIDE, bottom = 16.dp),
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
                Modifier.align(Alignment.Center).padding(horizontal = SIDE),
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
private fun Rules(rules: ChatRules) {
    val parts =
        listOfNotNull(
            stringResource(R.string.chat_rule_emotes).takeIf { rules.emotesOnly },
            stringResource(R.string.chat_rule_subscribers).takeIf { rules.subscribersOnly },
            stringResource(R.string.chat_rule_followers).takeIf { rules.followersOnlyMinutes != null },
            stringResource(R.string.chat_rule_slow, rules.slowSeconds).takeIf { rules.slowSeconds > 0 },
        )
    if (parts.isEmpty()) return
    Row(
        Modifier.padding(start = SIDE + 4.dp, top = 9.dp, end = SIDE, bottom = 5.dp),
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

/** Where messages are written, and the way to what can be set. Neither has anything behind it yet. */
@Composable
private fun Composer() {
    val drawn = WindowInsets(bottom = 24.dp)
    Row(
        Modifier
            .windowInsetsPadding(WindowInsets.navigationBars.union(drawn).only(WindowInsetsSides.Bottom))
            .padding(start = SIDE, top = 12.dp, end = SIDE, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
                .notYet()
                .background(Tokens.color.surface, CircleShape)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(stringResource(R.string.chat_sign_in), color = Tokens.color.textQuiet, style = ChatText.line)
        }
        val settings = stringResource(R.string.chat_settings)
        Box(
            Modifier
                .size(52.dp)
                .notYet()
                .semantics { contentDescription = settings }
                .background(Tokens.color.surface, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(CommonR.drawable.ic_chat_more), null, Modifier.size(22.dp), tint = Tokens.color.text)
        }
    }
}
