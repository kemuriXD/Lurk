package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.HighlightType

/** What each switch turns on. Nothing for the two whose notices have no message. */
private val TYPES: Map<ChatHighlight, Set<HighlightType>> =
    mapOf(
        ChatHighlight.YOUR_NAME to setOf(HighlightType.MENTION),
        ChatHighlight.SUBS_AND_GIFTS to setOf(HighlightType.TWITCH_SUB, HighlightType.KICK_SUB),
        ChatHighlight.PINNED_MESSAGES to setOf(HighlightType.KICK_PINNED),
        ChatHighlight.BITS to setOf(HighlightType.TWITCH_CHEER),
        ChatHighlight.ANNOUNCEMENTS to setOf(HighlightType.TWITCH_ANNOUNCEMENT),
        ChatHighlight.RAIDS to setOf(HighlightType.TWITCH_RAID),
        ChatHighlight.SHARED_CHAT to setOf(HighlightType.TWITCH_SHARED_CHAT),
        ChatHighlight.CHARITY_DONATIONS to setOf(HighlightType.TWITCH_CHARITY),
        ChatHighlight.WATCH_STREAKS to setOf(HighlightType.TWITCH_WATCH_STREAK),
        ChatHighlight.HIGHLIGHTED_MESSAGES to setOf(HighlightType.CHANNEL_POINTS_HIGHLIGHT),
        ChatHighlight.FIRST_MESSAGES to setOf(HighlightType.FIRST_MESSAGE),
        ChatHighlight.POWER_UPS to setOf(HighlightType.MESSAGE_EFFECT, HighlightType.GIGANTIFIED_EMOTE),
        ChatHighlight.MOD_ANNIVERSARIES to setOf(HighlightType.TWITCH_MOD_ANNIVERSARY),
        ChatHighlight.KICKS to setOf(HighlightType.KICKS_GIFT),
        ChatHighlight.HOSTS to setOf(HighlightType.KICK_HOST),
        ChatHighlight.CHAT_MOVING to setOf(HighlightType.KICK_CHAT_MOVING),
        ChatHighlight.REWARDS to setOf(HighlightType.KICK_REWARD),
    )

internal fun ChatSettings.highlightTypes(): Set<HighlightType> =
    TYPES.filterKeys(::isOn).values.flatMapTo(HashSet()) { it }

/** The switch that turns [type] off; null when it has none. */
internal fun switchOf(type: HighlightType): ChatHighlight? = TYPES.entries.firstOrNull { type in it.value }?.key
