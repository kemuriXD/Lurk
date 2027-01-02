package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.ChatWidth
import io.github.kemurixd.lurk.feature.chat.ChatPersonIntent
import io.github.kemurixd.lurk.feature.chat.ChatSettingsIntent

// The other way, for what the viewer chooses. The names are those of ChatSettingWords.kt.

fun turnHighlight(
    name: String,
    on: Boolean,
): ChatSettingsIntent = ChatSettingsIntent.SetHighlight(ChatHighlight.valueOf(name), on)

fun chooseTextSize(name: String): ChatSettingsIntent = ChatSettingsIntent.SetTextSize(ChatSize.valueOf(name))

fun chooseEmoteSize(name: String): ChatSettingsIntent = ChatSettingsIntent.SetEmoteSize(ChatSize.valueOf(name))

fun choosePlace(name: String): ChatSettingsIntent = ChatSettingsIntent.SetPlace(ChatPlace.valueOf(name))

fun chooseWidth(name: String): ChatSettingsIntent = ChatSettingsIntent.SetWidth(ChatWidth.valueOf(name))

fun chooseDockedWidth(name: String): ChatSettingsIntent = ChatSettingsIntent.SetDockedWidth(ChatWidth.valueOf(name))

/** Takes back a [ChatPersonIntent.Hide] in the chat of [channel]. */
fun showAgain(
    channel: ChannelRef,
    id: String,
): ChatPersonIntent = ChatPersonIntent.Show(channel.platform, id)
