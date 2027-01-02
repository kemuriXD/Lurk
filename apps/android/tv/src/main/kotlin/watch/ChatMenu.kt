package io.github.kemurixd.lurk.android.tv.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.requestFocus
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kemurixd.lurk.android.common.ui.PlatformLogo
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private val PANEL_WIDTH = 330.dp
private val MARGIN = 24.dp
private val MOST_HEIGHT = 492.dp
private const val PANEL_STRENGTH = 0.8f
private const val LINE_STRENGTH = 0.12f

/** As dark as chat's own box, whatever that is set to. */
internal val PanelGround = Tokens.dark.background.copy(alpha = PANEL_STRENGTH)

/** The settings of chat, on the other side of the page, so that what they change is seen at once. */
@Composable
internal fun ChatMenu(
    remote: ChatRemote,
    modifier: Modifier = Modifier,
) {
    val page = remote.page ?: return
    if (!page.isList) {
        ChatPlacing(remote.settings, page, modifier)
        return
    }
    val start = if (remote.settings.isOnLeft) PAGE - MARGIN - PANEL_WIDTH else MARGIN
    Column(
        modifier
            .offset(start, MARGIN)
            .width(PANEL_WIDTH)
            .heightIn(max = MOST_HEIGHT)
            .background(PanelGround, BoxShape)
            .testTag(CHAT_MENU),
    ) {
        Title(page, remote.platform)
        // Each page starts at its own top.
        key(page) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                remote.lines.forEachIndexed { index, group ->
                    if (index > 0) Between()
                    (group.first() as? ChatChoice.Turn)?.let { Section(it.highlight.platform) }
                    group.forEach { key(it) { Choice(it, page.lineHeight, remote) } }
                }
            }
        }
    }
}

internal val PAGE = 960.dp

/** Names for tests to find the settings by. */
internal const val CHAT_MENU = "chat settings"

private val ChatPage.lineHeight: Dp
    get() =
        when (this) {
            ChatPage.SETTINGS -> 52.dp
            ChatPage.HIGHLIGHTS -> 42.dp
            else -> 40.dp
        }

@Composable
private fun Title(
    page: ChatPage,
    platform: Platform?,
) = Row(
    Modifier.height(68.dp).padding(start = 28.dp, top = 18.dp, bottom = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(
        stringResource(page.title),
        Modifier.semantics { heading() },
        color = Tokens.color.onVideo,
        style = TextTokens.Tv.page.copy(fontSize = 26.sp),
        maxLines = 1,
    )
    if (page == ChatPage.HIGHLIGHTS && platform != null) PlatformLogo(platform, size = 20.dp)
}

@Composable
private fun Between() =
    Box(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(Line),
    )

private val Line = Color.White.copy(alpha = LINE_STRENGTH)

@Composable
private fun Section(platform: Platform?) =
    Text(
        platform?.let { stringResource(CommonR.string.chat_only_on, it.label) }
            ?: stringResource(CommonR.string.chat_everywhere),
        Modifier.padding(start = 16.dp, top = 2.dp, bottom = 4.dp).semantics { heading() },
        color = Tokens.color.onVideoQuiet,
        style = ChatText.button,
        maxLines = 1,
    )

@Composable
private fun Choice(
    choice: ChatChoice,
    height: Dp,
    remote: ChatRemote,
) {
    val settings = remote.settings
    val isFocused = remote.focused == choice
    val isOn = settings.turned(choice)
    val isChosen = settings.isChosen(choice)
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(isFocused) { if (isFocused) view.bringIntoView() }
    val color = if (isFocused) Tokens.color.onText else Tokens.color.onVideo
    Row(
        Modifier
            .bringIntoViewRequester(view)
            .fillMaxWidth()
            .height(height)
            .background(if (isFocused) Tokens.color.text else Color.Transparent, RoundedCornerShape(14.dp))
            .semantics(mergeDescendants = true) {
                focused = isFocused
                role = if (isOn == null) Role.Button else Role.Switch
                if (isOn != null) toggleableState = ToggleableState(isOn)
                if (isChosen) selected = true
                requestFocus {
                    remote.focus(choice)
                    true
                }
                onClick {
                    remote.press(choice)
                    true
                }
            }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        settings.iconOf(choice)?.let {
            Icon(painterResource(it), contentDescription = null, Modifier.size(22.dp), tint = color)
            Spacer(Modifier.width(12.dp))
        }
        Text(choice.label(), Modifier.weight(1f), color = color, style = TextTokens.Tv.menu, maxLines = 1)
        settings.valueOf(choice)?.let {
            val quiet = if (isFocused) color.copy(alpha = VALUE_STRENGTH) else Tokens.color.onVideoQuiet
            Text(it, color = quiet, style = TextTokens.Tv.time, maxLines = 1)
            Spacer(Modifier.width(12.dp))
        }
        when {
            isOn != null -> Switch(isOn, isFocused)
            isChosen -> Icon(painterResource(CommonR.drawable.ic_check), null, Modifier.size(20.dp), tint = color)
            choice.opensList -> Onwards(color.copy(alpha = VALUE_STRENGTH))
        }
    }
}

private const val VALUE_STRENGTH = 0.62f

private val ChatChoice.opensList: Boolean
    get() = this is ChatChoice.Open && what != ChatChoice.What.BY_HAND

@Composable
private fun Onwards(color: Color) =
    Icon(painterResource(CommonR.drawable.ic_chat_right), contentDescription = null, Modifier.size(20.dp), tint = color)

/** Whether a switch is on, or null for what is none. */
private fun ChatSettings.turned(choice: ChatChoice): Boolean? =
    when (choice) {
        ChatChoice.OverVideo -> dockedOver
        is ChatChoice.Turn -> isOn(choice.highlight)
        else -> null
    }

/** The bright colour is hard to see on white. */
private val OnWhite = Color(0xFF0D808F)
private val Off = Color(0xFF3A3E46)
private val OffOnWhite = Color(0xFFC6CBD2)

@Composable
private fun Switch(
    isOn: Boolean,
    isFocused: Boolean,
) {
    val track =
        when {
            isOn -> if (isFocused) OnWhite else Tokens.dark.accent
            else -> if (isFocused) OffOnWhite else Off
        }
    Box(Modifier.size(44.dp, 26.dp).background(track, CircleShape)) {
        Box(Modifier.offset(if (isOn) 21.dp else 3.dp, 3.dp).size(20.dp).background(Color.White, CircleShape))
    }
}
