package io.github.kemurixd.lurk.android.tv.watch

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.kemurixd.lurk.android.common.ui.chat.icon
import io.github.kemurixd.lurk.android.common.ui.chat.label
import io.github.kemurixd.lurk.android.tv.R
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatWidth
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** What a page is called at its top. The last two have a hint instead. */
@get:StringRes
internal val ChatPage.title: Int
    get() =
        when (this) {
            ChatPage.POSITION -> R.string.tv_chat_position
            ChatPage.BACKGROUND -> CommonR.string.chat_background
            ChatPage.TEXT_SIZE -> CommonR.string.chat_text_size
            ChatPage.HIGHLIGHTS -> CommonR.string.chat_highlights
            else -> CommonR.string.chat_settings
        }

@Composable
internal fun ChatChoice.label(): String =
    when (this) {
        is ChatChoice.Open -> stringResource(what.names.first)
        ChatChoice.OverVideo -> stringResource(R.string.tv_chat_over_video)
        ChatChoice.Dock -> stringResource(R.string.tv_chat_docked)
        is ChatChoice.At -> stringResource(place.names.first)
        is ChatChoice.Background -> stringResource(R.string.tv_chat_percent, percent)
        is ChatChoice.Text -> stringResource(size.label)
        is ChatChoice.Turn -> stringResource(highlight.label)
    }

/** Steps of one thing have none. That of the position shows where chat is. */
@DrawableRes
internal fun ChatSettings.iconOf(choice: ChatChoice): Int? =
    when (choice) {
        is ChatChoice.Open -> {
            when {
                choice.what != ChatChoice.What.POSITION -> choice.what.names.second
                docked -> R.drawable.tv_chat_docked
                else -> place.names.second
            }
        }

        ChatChoice.OverVideo -> {
            R.drawable.tv_chat_at_right
        }

        ChatChoice.Dock -> {
            R.drawable.tv_chat_docked
        }

        is ChatChoice.At -> {
            choice.place.names.second
        }

        is ChatChoice.Background, is ChatChoice.Text -> {
            null
        }

        is ChatChoice.Turn -> {
            choice.highlight.icon
        }
    }

/** What a line that leads to another page says about how it is now. */
@Composable
internal fun ChatSettings.valueOf(choice: ChatChoice): String? =
    when ((choice as? ChatChoice.Open)?.what) {
        ChatChoice.What.POSITION -> {
            stringResource(
                when {
                    docked -> R.string.tv_chat_docked
                    place == ChatPlace.FREE -> R.string.tv_chat_placed
                    else -> place.names.first
                },
            )
        }

        ChatChoice.What.MESSAGES -> {
            messagesShown.toString()
        }

        ChatChoice.What.WIDTH -> {
            stringResource((if (docked) dockedWidth else width).label)
        }

        ChatChoice.What.BACKGROUND -> {
            stringResource(R.string.tv_chat_percent, shownBackground)
        }

        ChatChoice.What.TEXT_SIZE -> {
            stringResource(textSize.label)
        }

        else -> {
            null
        }
    }

private val ChatWidth.label: Int
    get() =
        when (this) {
            ChatWidth.NARROW -> R.string.tv_chat_narrow
            ChatWidth.MEDIUM -> R.string.tv_chat_medium
            ChatWidth.WIDE -> R.string.tv_chat_wide
        }

private val ChatChoice.What.names: Pair<Int, Int>
    get() =
        when (this) {
            ChatChoice.What.POSITION -> R.string.tv_chat_position to R.drawable.tv_chat_at_right
            ChatChoice.What.MESSAGES -> R.string.tv_chat_messages to R.drawable.tv_chat_lines
            ChatChoice.What.WIDTH -> R.string.tv_chat_width to R.drawable.tv_chat_width
            ChatChoice.What.BACKGROUND -> CommonR.string.chat_background to CommonR.drawable.ic_chat_contrast
            ChatChoice.What.TEXT_SIZE -> CommonR.string.chat_text_size to CommonR.drawable.ic_chat_text
            ChatChoice.What.HIGHLIGHTS -> CommonR.string.chat_highlights to CommonR.drawable.ic_chat_star
            ChatChoice.What.BY_HAND -> R.string.tv_chat_by_hand to R.drawable.tv_chat_free
        }

private val ChatPlace.names: Pair<Int, Int>
    get() =
        when (this) {
            ChatPlace.RIGHT -> R.string.tv_chat_right to R.drawable.tv_chat_at_right
            ChatPlace.LEFT -> R.string.tv_chat_left to R.drawable.tv_chat_at_left
            ChatPlace.TOP_RIGHT -> R.string.tv_chat_top_right to R.drawable.tv_chat_top_right
            ChatPlace.BOTTOM_RIGHT -> R.string.tv_chat_bottom_right to R.drawable.tv_chat_bottom_right
            ChatPlace.TOP_LEFT -> R.string.tv_chat_top_left to R.drawable.tv_chat_top_left
            ChatPlace.BOTTOM_LEFT -> R.string.tv_chat_bottom_left to R.drawable.tv_chat_bottom_left
            ChatPlace.BOTTOM -> R.string.tv_chat_bottom to R.drawable.tv_chat_bottom
            ChatPlace.FREE -> R.string.tv_chat_by_hand to R.drawable.tv_chat_free
        }
