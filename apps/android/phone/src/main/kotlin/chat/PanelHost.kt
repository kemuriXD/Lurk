package io.github.kemurixd.lurk.android.phone.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.PlatformLogo
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.chat.chatStyle
import io.github.kemurixd.lurk.android.common.ui.chat.rememberChatLines
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.feature.chat.ChatPerson
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** A sheet takes no more of the screen than this. */
private const val MOST = 0.9f
private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** The page that is open over an upright phone, if any. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PanelSheet(
    panels: ChatPanels,
    subject: PanelSubject,
) {
    val page = panels.top ?: return
    // Their messages can be many, so these come up halfway and are pulled up for more.
    val comesHalfway = panels.first is ChatPage.Person
    key(panels.first) {
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = !comesHalfway)
        ModalBottomSheet(
            onDismissRequest = panels::close,
            sheetState = state,
            shape = SheetShape,
            containerColor = Tokens.color.surface,
            scrimColor = Tokens.color.dim,
            dragHandle = { Handle() },
            contentWindowInsets = {
                WindowInsets.navigationBars.union(WindowInsets(bottom = BELOW)).union(WindowInsets.ime)
            },
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !panels.hasBelow),
        ) {
            BackHandler(panels.hasBelow, panels::back)
            val most = with(LocalWindowInfo.current.containerDpSize) { height * MOST }
            val size = PanelSize.Upright
            val room = Modifier.fillMaxWidth().heightIn(max = most).padding(start = size.start, end = size.end)
            val isTall = page is ChatPage.History || page is ChatPage.Highlights
            Column(if (isTall) room.fillMaxHeight(MOST) else room) {
                UprightTitle(page, panels, subject)
                Page(page, panels, subject, size)
            }
        }
    }
}

/** Under the last row, and more where the system's own buttons need it. */
private val BELOW = 36.dp

private const val HANDLE_ALPHA = 0.5f

@Composable
private fun Handle() =
    Box(
        Modifier
            .padding(top = 12.dp)
            .size(36.dp, 4.dp)
            .background(Tokens.color.textQuiet.copy(alpha = HANDLE_ALPHA), RoundedCornerShape(2.dp)),
    )

/** Most sheets of an upright phone begin with what they are about, without a title. */
@Composable
private fun UprightTitle(
    page: ChatPage,
    panels: ChatPanels,
    subject: PanelSubject,
) {
    when (page) {
        is ChatPage.Settings -> {
            Text(
                titleOf(page),
                Modifier.padding(start = 16.dp, top = 12.dp, bottom = 22.dp).semantics { heading() },
                color = Tokens.color.text,
                style = TextTokens.Phone.sheet,
            )
        }

        is ChatPage.Highlights, is ChatPage.History -> {
            TitleRow(page, panels, subject, Modifier.padding(start = 4.dp, top = 6.dp, end = 4.dp, bottom = 10.dp))
        }

        else -> {
            Unit
        }
    }
}

private val PANEL = 360.dp

/** The same at the side of a phone held sideways. [isOver] says that chat lies over the picture. */
@Composable
internal fun BoxScope.PanelAtTheSide(
    panels: ChatPanels,
    subject: PanelSubject,
    isOver: Boolean,
) {
    val page = panels.top ?: return
    BackHandler(onBack = panels::back)
    // What is set is seen in chat itself where that lies over the picture, so that stays in view.
    val isLeft = isOver && (panels.first is ChatPage.Settings)
    val cutout = WindowInsets.displayCutout.asPaddingValues()
    val way = LocalLayoutDirection.current
    val size =
        if (isLeft) {
            PanelSize.Sideways.copy(
                start = maxOf(FAR, cutout.calculateStartPadding(way)),
                end = PanelSize.Sideways.start,
            )
        } else {
            PanelSize.Sideways.copy(end = maxOf(PanelSize.Sideways.end, cutout.calculateEndPadding(way)))
        }
    val shape =
        if (isLeft) {
            RoundedCornerShape(topEnd = CORNER, bottomEnd = CORNER)
        } else {
            RoundedCornerShape(topStart = CORNER, bottomStart = CORNER)
        }
    Box(
        Modifier.matchParentSize().background(Tokens.color.dim).pointerInput(panels) {
            detectTapGestures { panels.close() }
        },
    )
    val content: @Composable () -> Unit = {
        val title = titleOf(page)
        Column(
            Modifier
                .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                .width(if (isLeft) PANEL + FAR - PanelSize.Sideways.end else PANEL)
                .fillMaxHeight()
                .testTag(PANEL_TAG)
                // Or a tap beside a row would close it.
                .pointerInput(Unit) { detectTapGestures {} }
                .background(Tokens.color.surface, shape)
                .windowInsetsPadding(WindowInsets.ime)
                .padding(start = size.start, end = size.end)
                .semantics { paneTitle = title },
        ) {
            TitleRow(page, panels, subject, Modifier.padding(top = if (isLeft) 8.dp else 12.dp, bottom = 4.dp))
            Page(page, panels, subject, size, isOver)
        }
    }
    if (isOver) LurkTheme(light = false, content) else content()
}

/** Where the camera can be. */
private val FAR: Dp = 44.dp
private val CORNER: Dp = 24.dp
internal const val PANEL_TAG = "panel"

@Composable
private fun TitleRow(
    page: ChatPage,
    panels: ChatPanels,
    subject: PanelSubject,
    modifier: Modifier = Modifier,
) = Row(modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
    RoundButton(CommonR.drawable.ic_chat_left, stringResource(R.string.chat_back), panels::back)
    Column(Modifier.weight(1f).padding(start = 12.dp, end = 12.dp)) {
        Text(
            titleOf(page),
            Modifier.semantics { heading() },
            color = Tokens.color.text,
            style = TextTokens.Phone.sheet,
            maxLines = 1,
        )
        if (page is ChatPage.History) {
            Text(
                stringResource(R.string.chat_history_where, subject.stream.displayName),
                color = Tokens.color.textQuiet,
                style = ChatText.small,
                maxLines = 1,
            )
        }
    }
    AtTheEnd(page, panels, subject)
}

@Composable
private fun RowScope.AtTheEnd(
    page: ChatPage,
    panels: ChatPanels,
    subject: PanelSubject,
) {
    when (page) {
        is ChatPage.Highlights -> {
            PlatformLogo(
                subject.stream.channel.platform,
                Modifier.padding(end = 12.dp).align(Alignment.CenterVertically),
                size = 20.dp,
                on = Tokens.color.surface,
            )
        }

        is ChatPage.History -> {
            val website = subject.person()?.history?.website ?: return
            RoundButton(
                CommonR.drawable.ic_chat_ext,
                stringResource(R.string.chat_history_browser),
                { panels.onLink(website) },
            )
        }

        else -> {
            Unit
        }
    }
}

@Composable
private fun titleOf(page: ChatPage): String =
    when (page) {
        is ChatPage.Line -> stringResource(R.string.chat_line)
        is ChatPage.Notice -> stringResource(R.string.chat_notice)
        is ChatPage.Person -> stringResource(R.string.chat_person_about, page.author.name)
        is ChatPage.History -> stringResource(R.string.chat_history_title, page.author.name)
        is ChatPage.Emote -> stringResource(R.string.chat_emote)
        is ChatPage.Settings -> stringResource(CommonR.string.chat_settings)
        is ChatPage.Highlights -> stringResource(CommonR.string.chat_highlights)
    }

private const val CARD = 0.15f

@Composable
private fun Page(
    page: ChatPage,
    panels: ChatPanels,
    subject: PanelSubject,
    size: PanelSize,
    isOver: Boolean = false,
) {
    val stream = subject.stream
    val platform = stream.channel.platform
    val style = chatStyle(subject.settings, gap = 0, CARD, Tokens.color == Tokens.light, canBeTapped = true)
    val lines = rememberChatLines(style)
    val theirs = rememberChatLines(style.copy(showNames = false, showTimes = true))
    when (page) {
        is ChatPage.Line -> {
            LinePage(page, platform, panels, lines, size)
        }

        is ChatPage.Notice -> {
            NoticePage(page, subject.now, panels, lines, size)
        }

        is ChatPage.Emote -> {
            EmotePage(page.emote, stream.displayName, panels, lines, size)
        }

        is ChatPage.Settings -> {
            SettingsPage(subject.settings, isOver, panels, size)
        }

        is ChatPage.Highlights -> {
            HighlightsPage(subject.settings, platform, panels, size)
        }

        is ChatPage.Person -> {
            val known = subject.person()?.takeIf { it.author.id == page.author.id }
            val person = known ?: ChatPerson(page.author, ChannelRef(platform, page.author.channelLogin))
            PersonPage(person, panels, theirs, size)
        }

        is ChatPage.History -> {
            HistoryPage(page.author.name, subject.person()?.history, subject.now, panels, theirs, size)
        }
    }
}
