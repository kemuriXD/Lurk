package io.github.kemurixd.lurk.android.tv.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kemurixd.lurk.android.common.app.ShownChat
import io.github.kemurixd.lurk.android.common.ui.chat.ChatList
import io.github.kemurixd.lurk.android.common.ui.chat.ChatNoticeCard
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.chat.NoticeLook
import io.github.kemurixd.lurk.android.common.ui.chat.QuietChat
import io.github.kemurixd.lurk.android.common.ui.chat.ReconnectingPill
import io.github.kemurixd.lurk.android.common.ui.chat.SevenTvCard
import io.github.kemurixd.lurk.android.common.ui.chat.chatStyle
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.R
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.feature.chat.ChatConnection
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import kotlin.math.max
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private val LEFT = 638.dp
private val TOP = 32.dp
private val WIDTH = 298.dp
private val HEIGHT = 476.dp
private const val LINE_GAP = 14
private const val CARD_STRENGTH = 0.22f
private const val WHOLE = 100f

/** What notices and the line at the bottom are filled with, thinly enough to see the picture through. */
private val OnBox = Color.White.copy(alpha = 0.1f)
private val Notice = NoticeLook.onBox(OnBox)

/** Chat over the picture, for as long as it is shown. */
@Composable
internal fun TvChat(
    chat: ShownChat,
    now: () -> Instant,
    modifier: Modifier = Modifier,
) {
    val state by chat.state.collectAsStateWithLifecycle()
    val settings by chat.settings.collectAsStateWithLifecycle()
    TvChatBox(state, settings, now, modifier)
}

/** The box in the place it starts in. It is only looked at: the remote never goes into it. */
@Composable
internal fun TvChatBox(
    state: ChatUiState,
    settings: ChatSettings,
    now: () -> Instant,
    modifier: Modifier = Modifier,
) {
    val strength = max(settings.background, ChatSettings.LEAST_TV_BACKGROUND) / WHOLE
    Box(modifier.offset(LEFT, TOP).size(WIDTH, HEIGHT).testTag(TvWatchTags.CHAT)) {
        // By itself, so that it isn't drawn again with every line.
        Box(
            Modifier
                .fillMaxSize()
                .background(Tokens.dark.background.copy(alpha = strength), RoundedCornerShape(20.dp)),
        )
        Column(Modifier.fillMaxSize().padding(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 10.dp)) {
            Notices(state, now)
            Box(Modifier.fillMaxWidth().weight(1f)) {
                ChatList(
                    state.rows,
                    chatStyle(settings, gap = LINE_GAP, cardStrength = CARD_STRENGTH),
                    Modifier.fillMaxSize(),
                    scrolls = false,
                )
                if (state.rows.isEmpty()) Empty(state.connection, Modifier.matchParentSize())
            }
            if (state.connection == ChatConnection.RECONNECTING) ReconnectingPill(Modifier.padding(top = 12.dp))
            FromYourPhone(Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun Notices(
    state: ChatUiState,
    now: () -> Instant,
) {
    val trouble = state.emotes.sevenTvTrouble
    if (state.notices.isEmpty() && trouble == null) return
    Column(
        Modifier.padding(top = 4.dp, bottom = LINE_GAP.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        trouble?.let { SevenTvCard(it.message, stringResource(CommonR.string.not_responding, "7TV"), Notice) }
        state.notices.forEach { ChatNoticeCard(it, now, Notice) }
    }
}

@Composable
private fun Empty(
    connection: ChatConnection,
    modifier: Modifier = Modifier,
) = Box(modifier) {
    val color = Tokens.color.onVideoQuiet
    when (connection) {
        // It goes on trying to join when it can't.
        ChatConnection.JOINING, ChatConnection.CANT_CONNECT -> {
            Text(
                stringResource(CommonR.string.chat_joining),
                Modifier.align(Alignment.BottomStart),
                color = color,
                style = ChatText.line,
            )
        }

        ChatConnection.CONNECTED -> {
            QuietChat(painterResource(R.drawable.tv_chat), color, Modifier.align(Alignment.Center))
        }

        ChatConnection.NONE, ChatConnection.RECONNECTING -> {
            Unit
        }
    }
}

@Composable
private fun FromYourPhone(modifier: Modifier = Modifier) =
    Row(
        modifier.fillMaxWidth().height(34.dp).background(OnBox, CircleShape),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = Tokens.color.onVideoQuiet
        Icon(painterResource(CommonR.drawable.ic_chat_phone), null, Modifier.size(17.dp), tint = color)
        Text(
            stringResource(R.string.tv_chat_from_phone),
            color = color,
            style = ChatText.button,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
