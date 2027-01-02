package io.github.kemurixd.lurk.android.tv.watch

import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.chat.ChatSettingsIntent

/** What the core makes of [change], of those that the TV asks for. */
internal fun ChatSettings.after(change: ChatIntent): ChatSettings =
    when (change) {
        is ChatSettingsIntent.SetPlace -> copy(place = change.place, docked = false)
        is ChatSettingsIntent.PutAt -> copy(place = ChatPlace.FREE, spot = change.spot, docked = false)
        is ChatSettingsIntent.SetDocked -> copy(docked = change.on)
        is ChatSettingsIntent.SetDockedOver -> copy(dockedOver = change.on)
        is ChatSettingsIntent.SetDockedWidth -> copy(dockedWidth = change.width)
        is ChatSettingsIntent.SetMessages -> copy(messages = change.count)
        is ChatSettingsIntent.SetWidth -> copy(width = change.width)
        is ChatSettingsIntent.SetBackground -> copy(background = change.percent)
        is ChatSettingsIntent.SetTextSize -> copy(textSize = change.size)
        is ChatSettingsIntent.SetHighlight -> withHighlight(change.highlight, change.on)
        else -> this
    }
