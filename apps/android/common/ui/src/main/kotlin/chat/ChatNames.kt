package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.kemurixd.lurk.android.common.ui.R
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatSize

/** How a highlight is called in the settings. */
@get:StringRes
val ChatHighlight.label: Int
    get() = NAMES.getValue(this).first

@get:DrawableRes
val ChatHighlight.icon: Int
    get() = NAMES.getValue(this).second

@get:StringRes
val ChatSize.label: Int
    get() =
        when (this) {
            ChatSize.SMALLEST -> R.string.chat_size_smallest
            ChatSize.SMALL -> R.string.chat_size_small
            ChatSize.NORMAL -> R.string.chat_size_normal
            ChatSize.LARGE -> R.string.chat_size_large
            ChatSize.LARGEST -> R.string.chat_size_largest
        }

private val NAMES: Map<ChatHighlight, Pair<Int, Int>> =
    mapOf(
        ChatHighlight.YOUR_NAME to (R.string.chat_highlight_your_name to R.drawable.ic_chat_at),
        ChatHighlight.SUBS_AND_GIFTS to (R.string.chat_highlight_subs_and_gifts to R.drawable.ic_chat_gift),
        ChatHighlight.PINNED_MESSAGES to (R.string.chat_highlight_pinned_messages to R.drawable.ic_chat_pin),
        ChatHighlight.POLLS_AND_PREDICTIONS to
            (R.string.chat_highlight_polls_and_predictions to R.drawable.ic_chat_poll),
        ChatHighlight.BITS to (R.string.chat_highlight_bits to R.drawable.ic_chat_bits),
        ChatHighlight.ANNOUNCEMENTS to (R.string.chat_highlight_announcements to R.drawable.ic_chat_mega),
        ChatHighlight.RAIDS to (R.string.chat_highlight_raids to R.drawable.ic_chat_raid),
        ChatHighlight.HYPE_TRAINS to (R.string.chat_highlight_hype_trains to R.drawable.ic_chat_train),
        ChatHighlight.SHARED_CHAT to (R.string.chat_highlight_shared_chat to R.drawable.ic_chat_people),
        ChatHighlight.CHARITY_DONATIONS to (R.string.chat_highlight_charity_donations to R.drawable.ic_chat_heart),
        ChatHighlight.WATCH_STREAKS to (R.string.chat_highlight_watch_streaks to R.drawable.ic_chat_flame),
        ChatHighlight.HIGHLIGHTED_MESSAGES to (R.string.chat_highlight_highlighted_messages to R.drawable.ic_chat_star),
        ChatHighlight.FIRST_MESSAGES to (R.string.chat_highlight_first_messages to R.drawable.ic_chat_spark),
        ChatHighlight.POWER_UPS to (R.string.chat_highlight_power_ups to R.drawable.ic_chat_bolt),
        ChatHighlight.MOD_ANNIVERSARIES to (R.string.chat_highlight_mod_anniversaries to R.drawable.ic_chat_shield),
        ChatHighlight.KICKS to (R.string.chat_highlight_kicks to R.drawable.ic_chat_coin),
        ChatHighlight.HOSTS to (R.string.chat_highlight_hosts to R.drawable.ic_chat_raid),
        ChatHighlight.CHAT_MOVING to (R.string.chat_highlight_chat_moving to R.drawable.ic_chat_move),
        ChatHighlight.REWARDS to (R.string.chat_highlight_rewards to R.drawable.ic_chat_star),
    )
