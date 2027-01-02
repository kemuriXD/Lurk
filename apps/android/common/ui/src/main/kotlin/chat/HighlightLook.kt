package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import io.github.kemurixd.lurk.android.common.ui.R
import io.github.kemurixd.lurk.core.model.HighlightType

private const val PURPLE = 0xFFA970FF.toInt()
private const val YELLOW = 0xFFF5C451.toInt()
private const val BLUE = 0xFF4FA8FF.toInt()
private const val GREEN = 0xFF5FD38D.toInt()
private const val TEAL = 0xFF4FD1DE.toInt()
private const val ORANGE = 0xFFFFB454.toInt()
private const val PINK = 0xFFFF7AA8.toInt()

/** On a light page the colours are too pale for text. */
private const val DARKER = 0.45f

/** The colour and the icon that a kind of highlight is known by. */
internal class HighlightLook(
    @ColorInt val color: Int,
    @DrawableRes val icon: Int,
)

@Suppress("CyclomaticComplexMethod")
internal fun lookOf(
    type: HighlightType,
    isGift: Boolean,
): HighlightLook =
    when (type) {
        HighlightType.TWITCH_SUB, HighlightType.KICK_SUB -> {
            HighlightLook(PURPLE, if (isGift) R.drawable.ic_chat_gift else R.drawable.ic_chat_star)
        }

        HighlightType.TWITCH_ANNOUNCEMENT -> {
            HighlightLook(BLUE, R.drawable.ic_chat_mega)
        }

        HighlightType.TWITCH_RAID, HighlightType.KICK_HOST -> {
            HighlightLook(BLUE, R.drawable.ic_chat_raid)
        }

        HighlightType.TWITCH_CHARITY -> {
            HighlightLook(PINK, R.drawable.ic_chat_heart)
        }

        HighlightType.TWITCH_WATCH_STREAK -> {
            HighlightLook(ORANGE, R.drawable.ic_chat_flame)
        }

        HighlightType.TWITCH_MOD_ANNIVERSARY -> {
            HighlightLook(GREEN, R.drawable.ic_chat_shield)
        }

        HighlightType.TWITCH_SHARED_CHAT -> {
            HighlightLook(TEAL, R.drawable.ic_chat_people)
        }

        HighlightType.KICKS_GIFT -> {
            HighlightLook(YELLOW, R.drawable.ic_chat_coin)
        }

        HighlightType.KICK_CHAT_MOVING -> {
            HighlightLook(BLUE, R.drawable.ic_chat_move)
        }

        HighlightType.TWITCH_CHEER -> {
            HighlightLook(YELLOW, R.drawable.ic_chat_spark)
        }

        HighlightType.MENTION -> {
            HighlightLook(ORANGE, R.drawable.ic_chat_at)
        }

        HighlightType.FIRST_MESSAGE -> {
            HighlightLook(GREEN, R.drawable.ic_chat_spark)
        }

        HighlightType.KICK_PINNED -> {
            HighlightLook(TEAL, R.drawable.ic_chat_pin)
        }

        HighlightType.KICK_REWARD,
        HighlightType.CHANNEL_POINTS_HIGHLIGHT,
        HighlightType.MESSAGE_EFFECT,
        HighlightType.GIGANTIFIED_EMOTE,
        HighlightType.SUB_ONLY_MODE,
        -> {
            HighlightLook(TEAL, R.drawable.ic_chat_star)
        }
    }

@ColorInt
internal fun HighlightLook.textColor(isLight: Boolean): Int =
    if (isLight) ColorUtils.blendARGB(color, 0xFF000000.toInt(), DARKER) else color
