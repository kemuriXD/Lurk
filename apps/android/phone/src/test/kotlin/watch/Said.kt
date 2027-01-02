package io.github.kemurixd.lurk.android.phone.watch

import android.os.Looper
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import io.github.kemurixd.lurk.android.common.ui.chat.chatWaitsFor
import io.github.kemurixd.lurk.android.common.ui.chat.isChatLaidOut
import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.feature.chat.ChatAuthor
import io.github.kemurixd.lurk.feature.chat.ChatColor
import io.github.kemurixd.lurk.feature.chat.ChatPicture
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatReply
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes

private fun person(
    name: String,
    color: Long,
) = ChatAuthor(name, name, name, ChatColor(color.toInt(), (color.toInt() ushr 1 and 0x7F7F7F) or (0xFF shl 24)))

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

internal val Given =
    listOf(
        line(
            30,
            Bram,
            "one year already",
        ).copy(highlight = HighlightType.TWITCH_SUB, heading = "bram subscribed for 12 months"),
        notice(31, HighlightType.TWITCH_SUB, "oddly_june gifted 5 subs"),
        line(
            32,
            Tofu,
            "for the next save",
        ).copy(highlight = HighlightType.TWITCH_CHEER, heading = "tofu cheered 500 bits"),
        notice(33, HighlightType.TWITCH_RAID, "maple_ is raiding with 240 viewers"),
    )

internal val OnKick =
    listOf(
        line(40, Tofu, "the King's Gambit please")
            .copy(highlight = HighlightType.KICK_REWARD, heading = "tofu redeemed Pick the opening"),
        notice(41, HighlightType.KICK_SUB, "oddly_june gifted subs to pinto and 4 others"),
        line(
            42,
            Pinto,
            "best game of the night",
        ).copy(highlight = HighlightType.KICKS_GIFT, heading = "pinto sent 500 Kicks"),
        notice(43, HighlightType.KICK_HOST, "maple_ is hosting with 240 viewers"),
        notice(44, HighlightType.KICK_CHAT_MOVING, "Chat is moving to softserve"),
    )

internal val MoreOfTwitch =
    listOf(
        notice(45, HighlightType.TWITCH_WATCH_STREAK, "maple_ watched 10 streams in a row"),
        line(
            46,
            Bram,
            "for a good cause",
        ).copy(highlight = HighlightType.TWITCH_CHARITY, heading = "bram donated $10 to charity"),
        line(47, Tofu, "hello from the chess side")
            .copy(highlight = HighlightType.TWITCH_SHARED_CHAT, heading = "From softserve's chat"),
        notice(48, HighlightType.TWITCH_MOD_ANNIVERSARY, "softserve, a moderator for 3 years"),
        line(49, Wren, "let him cook"),
    )

/** Blurred until somebody asks for it. */
internal val Hidden =
    ChatPiece.Emote(
        "a",
        "a",
        EmoteProvider.SEVENTV,
        EmoteScope.CHANNEL,
        ChatPicture(32, 32, listOf(EmoteImage(1, "https://pictures.invalid/a.webp"))),
        flagged = true,
    )

private const val MOST_MILLIS = 30_000L

/** Lines and their pictures are made on threads of their own, which the test's clock knows nothing of. */
internal fun ComposeTestRule.waitForChat() {
    val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(MOST_MILLIS)
    while (true) {
        shadowOf(Looper.getMainLooper()).idle()
        waitForIdle()
        val missing =
            onAllNodes(isRoot())
                .fetchSemanticsNodes(atLeastOneRootRequired = false)
                .firstNotNullOfOrNull { chatWaitsFor((it.root as ViewRootForTest).view) }
                ?: if (isChatLaidOut) return else "lines of a list that is gone"
        check(System.nanoTime() < end) { "Chat still doesn't show $missing after $MOST_MILLIS ms" }
        Thread.sleep(5)
    }
}
