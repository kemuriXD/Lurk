package io.github.kemurixd.lurk.android.phone.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.chat.icon
import io.github.kemurixd.lurk.android.common.ui.chat.label
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.chat.ChatSettingsIntent
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** So many percent from one step of the background to the next. */
private const val STEP = 5
private const val STEPS = 20

/** [isOver] says that chat lies over the picture, which then shows through as much as one likes. */
@Composable
internal fun SettingsPage(
    settings: ChatSettings,
    isOver: Boolean,
    panels: ChatPanels,
    size: PanelSize,
    modifier: Modifier = Modifier,
) = Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
    val change = panels.onIntent
    SizeSlider(CommonR.drawable.ic_chat_text, CommonR.string.chat_text_size, settings.textSize, size) {
        change(ChatSettingsIntent.SetTextSize(it))
    }
    SizeSlider(CommonR.drawable.ic_chat_smile, CommonR.string.chat_emote_size, settings.emoteSize, size) {
        change(ChatSettingsIntent.SetEmoteSize(it))
    }
    if (isOver) {
        SliderOption(
            CommonR.drawable.ic_chat_contrast,
            stringResource(CommonR.string.chat_background),
            size.slider,
            settings.background / STEP,
            0..STEPS,
            stringResource(CommonR.string.chat_percent, settings.background),
            { change(ChatSettingsIntent.SetBackground(it * STEP)) },
        )
    }
    SwitchOption(
        CommonR.drawable.ic_chat_clock,
        stringResource(CommonR.string.chat_show_times),
        size.setting,
        settings.showTimes,
        { change(ChatSettingsIntent.ShowTimes(it)) },
    )
    Option(
        CommonR.drawable.ic_chat_star,
        stringResource(CommonR.string.chat_highlights),
        size.setting,
        { panels.open(ChatPage.Highlights) },
    ) { Onwards() }
    Option(
        CommonR.drawable.ic_chat_sync,
        stringResource(CommonR.string.chat_reload_emotes),
        size.setting,
        {
            change(ChatIntent.ReloadEmotes)
            panels.close()
        },
    )
}

@Composable
private fun SizeSlider(
    icon: Int,
    text: Int,
    value: ChatSize,
    size: PanelSize,
    onChange: (ChatSize) -> Unit,
) = SliderOption(
    icon,
    stringResource(text),
    size.slider,
    value.ordinal,
    ChatSize.entries.indices,
    stringResource(value.label),
    { onChange(ChatSize.entries[it]) },
)

/** What stands out in the chat of a channel on [platform]. */
@Composable
internal fun HighlightsPage(
    settings: ChatSettings,
    platform: Platform?,
    panels: ChatPanels,
    size: PanelSize,
    modifier: Modifier = Modifier,
) = Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
    ChatHighlight.of(platform).groupBy { it.platform }.forEach { (on, highlights) ->
        val title =
            if (on == null) {
                stringResource(CommonR.string.chat_everywhere)
            } else {
                stringResource(CommonR.string.chat_only_on, on.label)
            }
        Section(title, size.section)
        highlights.forEach { highlight ->
            SwitchOption(
                highlight.icon,
                stringResource(highlight.label),
                size.highlight,
                settings.isOn(highlight),
                { panels.onIntent(ChatSettingsIntent.SetHighlight(highlight, it)) },
            )
        }
    }
}
