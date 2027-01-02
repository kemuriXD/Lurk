package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.ChatWidth
import io.github.kemurixd.lurk.core.model.Paint
import io.github.kemurixd.lurk.feature.chat.ChatHistory
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import io.github.kemurixd.lurk.feature.chat.ChatPersonIntent
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind
import io.github.kemurixd.lurk.feature.chat.ChatSettingsIntent
import io.github.kemurixd.lurk.feature.chat.ChatUiState

// What chat has in enums, as words and numbers. Every enum that Swift reads leaves about 50 bytes in memory
// for good (KT-92451), and a busy chat has hundreds of thousands of rows.

/** A quiet line about the chat itself. */
fun isLine(row: ChatRow): Boolean = row.kind == ChatRowKind.LINE

/** The name of its [ChatRow.highlight], such as "TWITCH_RAID". */
fun highlightOf(row: ChatRow): String? = row.highlight?.name

/** The name of its provider, such as "SEVENTV". */
fun providerOf(emote: ChatPiece.Emote): String = emote.provider.name

/** The name of its scope, such as "CHANNEL". */
fun scopeOf(emote: ChatPiece.Emote): String = emote.scope.name

/** The bits of its FrankerFaceZ effects together, 0 for none. */
fun effectsOf(emote: ChatPiece.Emote): Int = emote.effects.fold(0) { bits, effect -> bits or effect.bit }

/** The name of its function, such as "LINEAR_GRADIENT". */
fun functionOf(paint: Paint): String = paint.function.name

/** The name of its connection, such as "JOINING". */
fun connectionOf(chat: ChatUiState): String = chat.connection.name

/** The name of its state, such as "LOCKED". */
fun stateOf(prediction: ChatNotice.Prediction): String = prediction.state.name

/** The name of its text size, such as "NORMAL". */
fun textSizeOf(settings: ChatSettings): String = settings.textSize.name

/** The name of its emote size, such as "NORMAL". */
fun emoteSizeOf(settings: ChatSettings): String = settings.emoteSize.name

/** The name of where chat is on a phone held sideways, such as "BESIDE". */
fun sidewaysOf(settings: ChatSettings): String = settings.sideways.name

/** The name of where the box is on a TV, such as "TOP_RIGHT". */
fun placeOf(settings: ChatSettings): String = settings.place.name

/** The name of how wide the box is, such as "MEDIUM". */
fun widthOf(settings: ChatSettings): String = settings.width.name

/** The same for chat that is docked. */
fun dockedWidthOf(settings: ChatSettings): String = settings.dockedWidth.name

/** The names of the highlights that are on. */
fun highlightsOf(settings: ChatSettings): List<String> = ChatHighlight.entries.filter(settings::isOn).map { it.name }

/** The name of what turns off rows like this one, such as "RAIDS". Null when nothing does. */
fun switchOf(row: ChatRow): String? = row.switch?.name

/** The name of its state, such as "LOADING". */
fun stateOf(history: ChatHistory): String = history.state.name

// The other way, for what the viewer chooses. The names are those above.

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
