package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.model.Paint
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind

// What a row of chat has in enums, as words and numbers. Every enum that Swift reads leaves about 50 bytes in memory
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
