package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.ChatSpot
import io.github.kemurixd.lurk.core.model.ChatWidth
import io.github.kemurixd.lurk.core.model.SidewaysChat

/** One change to [ChatSettings]. It is saved, and applies to what is on screen. See [ChatViewModel.settings]. */
sealed interface ChatSettingsIntent : ChatIntent {
    data class SetTextSize(
        val size: ChatSize,
    ) : ChatSettingsIntent

    data class SetEmoteSize(
        val size: ChatSize,
    ) : ChatSettingsIntent

    data class ShowTimes(
        val on: Boolean,
    ) : ChatSettingsIntent

    /** Also how "Turn off this type" works, from a notice or a line in chat. */
    data class SetHighlight(
        val highlight: ChatHighlight,
        val on: Boolean,
    ) : ChatSettingsIntent

    data class BlurSensitive(
        val on: Boolean,
    ) : ChatSettingsIntent

    data class BlurUnlisted(
        val on: Boolean,
    ) : ChatSettingsIntent

    data class SetBackground(
        val percent: Int,
    ) : ChatSettingsIntent

    data class SetFrosted(
        val on: Boolean,
    ) : ChatSettingsIntent

    /** Ends docking too: the box is over the video then. */
    data class SetPlace(
        val place: ChatPlace,
    ) : ChatSettingsIntent

    /** Puts the box where the viewer wants it, which makes the place [ChatPlace.FREE]. */
    data class PutAt(
        val spot: ChatSpot,
    ) : ChatSettingsIntent

    data class SetDocked(
        val on: Boolean,
    ) : ChatSettingsIntent

    /** For chat that is docked: over the picture or beside it. */
    data class SetDockedOver(
        val on: Boolean,
    ) : ChatSettingsIntent

    data class SetMessages(
        val count: Int,
    ) : ChatSettingsIntent

    data class SetWidth(
        val width: ChatWidth,
    ) : ChatSettingsIntent

    data class SetDockedWidth(
        val width: ChatWidth,
    ) : ChatSettingsIntent

    data class SetSideways(
        val chat: SidewaysChat,
    ) : ChatSettingsIntent

    data class SetSidewaysWidth(
        val width: Int,
    ) : ChatSettingsIntent
}

@Suppress("CyclomaticComplexMethod")
internal fun ChatSettings.with(change: ChatSettingsIntent): ChatSettings =
    when (change) {
        is ChatSettingsIntent.SetTextSize -> copy(textSize = change.size)
        is ChatSettingsIntent.SetEmoteSize -> copy(emoteSize = change.size)
        is ChatSettingsIntent.ShowTimes -> copy(showTimes = change.on)
        is ChatSettingsIntent.SetHighlight -> withHighlight(change.highlight, change.on)
        is ChatSettingsIntent.BlurSensitive -> copy(blurSensitive = change.on)
        is ChatSettingsIntent.BlurUnlisted -> copy(blurUnlisted = change.on)
        is ChatSettingsIntent.SetBackground -> copy(background = change.percent.coerceIn(0, SOLID))
        is ChatSettingsIntent.SetFrosted -> copy(frosted = change.on)
        is ChatSettingsIntent.SetPlace -> copy(place = change.place, docked = false)
        is ChatSettingsIntent.PutAt -> copy(place = ChatPlace.FREE, spot = change.spot.onScreen(), docked = false)
        is ChatSettingsIntent.SetDocked -> copy(docked = change.on)
        is ChatSettingsIntent.SetDockedOver -> copy(dockedOver = change.on)
        is ChatSettingsIntent.SetMessages -> copy(messages = change.count.coerceIn(MESSAGES))
        is ChatSettingsIntent.SetWidth -> copy(width = change.width)
        is ChatSettingsIntent.SetDockedWidth -> copy(dockedWidth = change.width)
        is ChatSettingsIntent.SetSideways -> copy(sideways = change.chat)
        is ChatSettingsIntent.SetSidewaysWidth -> copy(sidewaysWidth = change.width.coerceAtLeast(0))
    }

private const val SOLID = 100
private val MESSAGES = ChatSettings.FEWEST_MESSAGES..ChatSettings.MOST_MESSAGES

private fun ChatSpot.onScreen() = ChatSpot(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
