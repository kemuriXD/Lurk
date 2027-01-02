package io.github.kemurixd.lurk.android.common.ui.chat

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.ChatPictures
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.ChoreographerTicks
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureClock
import io.github.kemurixd.lurk.feature.chat.ChatRow

/** What single lines of chat that are shown together share. */
@Stable
class ChatLines internal constructor(
    private val context: Context,
    internal val style: ChatStyle,
) {
    internal val pictures = ChatPictures.of(context)
    internal val clock = PictureClock(ChoreographerTicks(), LEAST_MILLIS)
    private val done = LruCache<String, Pair<ChatRow, SetRow>>(KEPT)
    private var setter: RowSetter? = null

    internal fun of(
        row: ChatRow,
        width: Int,
    ): SetRow {
        val setter = setter?.takeIf { it.width == width } ?: RowSetter(context, style, width).also { setter = it }
        done[row.id]?.let { (of, line) -> if (of === row && line.width == width) return line }
        return setter.set(row).also { done.put(row.id, row to it) }
    }

    internal fun reveal(row: ChatRow) {
        setter?.reveal(row.id)
        done.remove(row.id)
    }

    private companion object {
        const val KEPT = 100
        const val LEAST_MILLIS = 16
    }
}

@Composable
fun rememberChatLines(style: ChatStyle): ChatLines {
    val context = LocalContext.current
    val lines = remember(context, style) { ChatLines(context, style) }
    DisposableEffect(lines) {
        lines.clock.isOn = true
        onDispose { lines.clock.isOn = false }
    }
    return lines
}
