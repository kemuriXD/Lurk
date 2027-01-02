package io.github.kemurixd.lurk.android.phone.chat

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.chat.ChatLine
import io.github.kemurixd.lurk.android.common.ui.chat.ChatLines
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.feature.chat.ChatDay
import io.github.kemurixd.lurk.feature.chat.ChatHistory
import io.github.kemurixd.lurk.feature.chat.ChatHistoryState
import io.github.kemurixd.lurk.feature.chat.ChatPersonIntent
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** All that an archive has kept of somebody in this channel. [history] is null until it was asked. */
@Composable
internal fun HistoryPage(
    name: String,
    history: ChatHistory?,
    now: () -> Instant,
    panels: ChatPanels,
    lines: ChatLines,
    size: PanelSize,
    modifier: Modifier = Modifier,
) {
    val isEmpty = history?.days.isNullOrEmpty() && history?.search.isNullOrEmpty() && history?.hasMore != true
    when {
        history == null || history.state == ChatHistoryState.LOADING -> {
            Said(CommonR.drawable.ic_chat_sync, stringResource(R.string.chat_history_loading), size, modifier, {
                Tokens.color.accent
            })
        }

        history.state == ChatHistoryState.CANT_LOAD -> {
            Said(
                R.drawable.ic_chat,
                stringResource(R.string.chat_history_failed),
                size,
                modifier,
                why = stringResource(R.string.chat_history_failed_why),
            ) {
                WordButton(
                    stringResource(R.string.chat_history_again),
                    { panels.onIntent(ChatPersonIntent.OpenHistory) },
                    fill = Tokens.color.text,
                    color = Tokens.color.onText,
                )
                OpenSite(history, panels)
            }
        }

        history.state == ChatHistoryState.NOTHING_KEPT || isEmpty -> {
            Said(
                R.drawable.ic_chat,
                stringResource(R.string.chat_history_nothing, name),
                size,
                modifier,
                why = stringResource(R.string.chat_history_nothing_why),
            )
        }

        else -> {
            Kept(history, now, panels, lines, size, modifier)
        }
    }
}

/** The field to search in. */
private val HIGH: Dp = 48.dp
private val LOW: Dp = 42.dp

@Composable
private fun OpenSite(
    history: ChatHistory,
    panels: ChatPanels,
) = WordButton(
    stringResource(R.string.chat_history_open),
    { panels.onLink(history.website) },
    icon = CommonR.drawable.ic_chat_ext,
)

@Composable
private fun Kept(
    history: ChatHistory,
    now: () -> Instant,
    panels: ChatPanels,
    lines: ChatLines,
    size: PanelSize,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    Search(
        history.search,
        { panels.onIntent(ChatPersonIntent.SearchHistory(it)) },
        Modifier.padding(top = 4.dp, bottom = if (size.isSideways) 0.dp else 4.dp),
        if (size.isSideways) LOW else HIGH,
    )
    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
        history.days.forEach { day -> day(day, now, panels, lines, size) }
        if (history.days.isEmpty()) {
            item(key = "none") {
                Text(
                    stringResource(R.string.chat_history_not_found),
                    Modifier.padding(start = 4.dp, top = 18.dp),
                    color = Tokens.color.textQuiet,
                    style = ChatText.quiet,
                )
            }
        }
        if (history.hasMore) item(key = "more") { Older(history, panels) }
    }
}

private fun LazyListScope.day(
    day: ChatDay,
    now: () -> Instant,
    panels: ChatPanels,
    lines: ChatLines,
    size: PanelSize,
) {
    item(key = day.start.toEpochMilliseconds()) {
        Text(
            dayOf(day.start, now()),
            Modifier
                .padding(start = 4.dp, top = if (size.isSideways) 12.dp else 18.dp, bottom = LineGap)
                .semantics { heading() },
            color = Tokens.color.textQuiet,
            style = ChatText.quiet,
        )
    }
    items(day.rows, key = { it.id }) {
        ChatLine(it, lines, Modifier.padding(start = 4.dp, end = 4.dp, bottom = LineGap), panels::onTap)
    }
}

/** With the year where that isn't this one. */
@Composable
private fun dayOf(
    start: Instant,
    now: Instant,
): String {
    val zone = ZoneId.systemDefault()
    val day = start.toJavaInstant().atZone(zone).toLocalDate()
    val today = now.toJavaInstant().atZone(zone).toLocalDate()
    if (day == today) return stringResource(R.string.chat_history_today)
    val locale: Locale = LocalLocale.current.platformLocale
    val parts = if (day.year == today.year) "EEEEdMMMM" else "EEEEdMMMMy"
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, parts), locale).format(day)
}

/**
 * Gets the older ones when it comes into view. A search could go on for years that way, so then it waits for a press.
 */
@Composable
private fun Older(
    history: ChatHistory,
    panels: ChatPanels,
) {
    val isAsked = history.search.isNotEmpty() || history.moreFailed
    val ask by rememberUpdatedState { panels.onIntent(ChatPersonIntent.LoadMoreHistory) }
    LaunchedEffect(isAsked, history.loadingMore, history.days) { if (!isAsked && !history.loadingMore) ask() }
    Box(Modifier.fillMaxWidth().heightIn(min = 60.dp), Alignment.Center) {
        if (isAsked && !history.loadingMore) {
            val text = if (history.moreFailed) R.string.chat_history_again else R.string.chat_history_older
            WordButton(stringResource(text), { ask() })
        } else {
            Text(stringResource(R.string.chat_history_loading), color = Tokens.color.textQuiet, style = ChatText.quiet)
        }
    }
}

@Composable
private fun Search(
    search: String,
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = HIGH,
) {
    // Its own, as what comes back from the core can be a letter behind.
    var text by rememberSaveable { mutableStateOf(search) }
    val hint = stringResource(R.string.chat_history_search)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .background(Tokens.color.surfaceHigh, CircleShape)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(CommonR.drawable.ic_search), null, Modifier.size(20.dp), tint = Tokens.color.textQuiet)
        BasicTextField(
            text,
            {
                text = it
                onSearch(it)
            },
            Modifier.weight(1f).semantics { contentDescription = hint },
            textStyle = ChatText.line.copy(color = Tokens.color.text),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            singleLine = true,
            cursorBrush = SolidColor(Tokens.color.accent),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text(hint, color = Tokens.color.textQuiet, style = ChatText.line)
                    field()
                }
            },
        )
    }
}

/** What stands in for a list that isn't there. */
@Composable
private fun Said(
    @DrawableRes icon: Int,
    text: String,
    size: PanelSize,
    modifier: Modifier = Modifier,
    iconColor: @Composable () -> Color = { Tokens.color.textQuiet },
    why: String? = null,
    actions: (@Composable () -> Unit)? = null,
) = Column(
    modifier.fillMaxSize().padding(top = if (size.isSideways) 40.dp else 150.dp),
    Arrangement.spacedBy(10.dp),
    Alignment.CenterHorizontally,
) {
    Icon(painterResource(icon), contentDescription = null, Modifier.size(34.dp), tint = iconColor())
    Text(text, color = Tokens.color.text, style = TextTokens.Phone.sheet, textAlign = TextAlign.Center)
    if (why != null) {
        Text(
            why,
            Modifier.padding(horizontal = 20.dp),
            color = Tokens.color.textQuiet,
            style = TextTokens.Phone.body,
            textAlign = TextAlign.Center,
        )
    }
    if (actions != null) {
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) { actions() }
    }
}
