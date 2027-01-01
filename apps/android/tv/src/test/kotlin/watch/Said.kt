package io.github.kemurixd.lurk.android.tv.watch

import android.os.Looper
import androidx.compose.ui.test.junit4.ComposeTestRule
import io.github.kemurixd.lurk.android.tv.NOW
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.feature.chat.ChatAuthor
import io.github.kemurixd.lurk.feature.chat.ChatColor
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatReply
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind
import org.robolectric.Shadows.shadowOf
import kotlin.time.Duration.Companion.minutes

private fun person(
    name: String,
    color: Long,
) = ChatAuthor(name, name, name, ChatColor(color.toInt(), color.toInt()))

internal val Pinto = person("pinto", 0xFF7CC7FF)
internal val Dashh = person("dashh", 0xFFFF8A8A)
internal val Maple = person("maple_", 0xFF9BE08A)
internal val Tofu = person("tofu", 0xFFF2D06B)
internal val Bram = person("bram", 0xFFF5B27A)
internal val Wren = person("wren", 0xFFC6E377)

/** What [author] wrote, [id] minutes into the chat. */
internal fun line(
    id: Int,
    author: ChatAuthor,
    vararg pieces: ChatPiece,
) = ChatRow("$id", ChatRowKind.MESSAGE, NOW + id.minutes, author, pieces.toList())

internal fun line(
    id: Int,
    author: ChatAuthor,
    text: String,
) = line(id, author, ChatPiece.Text(text))

/** One that only says what happened. */
internal fun notice(
    id: Int,
    type: HighlightType,
    heading: String,
) = ChatRow("$id", ChatRowKind.MESSAGE, NOW + id.minutes, null, emptyList(), heading, type)

internal val Said =
    listOf(
        line(1, Pinto, "first time here, is this the last round of the cup?"),
        line(2, Dashh, "nope"),
        line(3, Maple, "top corner"),
        line(4, Tofu, "still in it"),
        line(5, Bram, "he saw that one coming a mile off, and still went the wrong way"),
        line(6, Wren, "let him cook"),
        line(7, Dashh, "next one goes left, calling it"),
        line(8, Wren, ChatPiece.Text("clip: "), ChatPiece.Link("clips.invalid/save", "https://clips.invalid/save")),
        line(9, Pinto, "wow"),
        line(10, Maple, "that save"),
    )

internal val Answers =
    listOf(
        line(1, Pinto, "first time here, is this the last round of the cup?"),
        line(2, Maple, "yes, winner takes it")
            .copy(reply = ChatReply("pinto", "first time here, is this the last round of the cup?")),
        line(3, Dashh, "").copy(pieces = emptyList(), deleted = true),
        ChatRow("4", ChatRowKind.LINE, null, null, emptyList(), heading = "Chat was cleared"),
        line(5, Wren, ChatPiece.Mention("@you", "you", isSelf = true), ChatPiece.Text(" did you see that one?"))
            .copy(highlight = HighlightType.MENTION, heading = "wren mentioned you"),
        line(6, Tofu, "waves at everybody").copy(action = true),
    )

/** Lines are laid out on a thread of their own, which the test's clock knows nothing of. */
internal fun ComposeTestRule.waitForChat() {
    waitForIdle()
    repeat(10) {
        Thread.sleep(50)
        shadowOf(Looper.getMainLooper()).idle()
    }
    waitForIdle()
}
