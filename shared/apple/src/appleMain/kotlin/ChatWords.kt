package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.model.Paint
import io.github.kemurixd.lurk.feature.chat.ChatHistory
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind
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

/** The name of what turns off rows like this one, such as "RAIDS". Null when nothing does. */
fun switchOf(row: ChatRow): String? = row.switch?.name

/** The name of its state, such as "LOADING". */
fun stateOf(history: ChatHistory): String = history.state.name
