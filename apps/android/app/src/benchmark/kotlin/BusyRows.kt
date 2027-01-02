package io.github.kemurixd.lurk.android.app

import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.feature.chat.ChatAuthor
import io.github.kemurixd.lurk.feature.chat.ChatBadge
import io.github.kemurixd.lurk.feature.chat.ChatColor
import io.github.kemurixd.lurk.feature.chat.ChatPicture
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatReply
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind
import kotlin.random.Random
import kotlin.time.Clock

/** What the addresses of the made-up pictures begin with. */
internal const val BUSY_PICTURES = "busy:"

private const val SEED = 7
private const val PEOPLE = 200
private const val BADGES = 4
private const val BADGE_SIZE = 18
private const val EMOTES = 60
private const val EMOTE_SIZE = 32
private const val MOVING_FILES = 12
private const val STILL_FILES = 6

/** One of this many emotes stays still. */
private const val STILL_EVERY = 4
private const val MOST_WORDS = 14
private const val MOST_EMOTES = 4
private const val SHARE_WITH_EMOTES = 0.65
private const val SHARE_WITH_BADGE = 0.5
private const val REPLY_EVERY = 12
private const val HIGHLIGHT_EVERY = 25
private const val DELETED_EVERY = 60

private val Scales = listOf(1, 2, 4)
private val Wide = mapOf(2 to 48, 6 to 76, 9 to 40)
private val Colors = listOf(0xFF7CC7FF, 0xFFFF8A8A, 0xFF9BE08A, 0xFFF2D06B, 0xFFC9A6FF, 0xFFF5B27A).map { it.toInt() }
private val Words =
    "that was so close what a save he never dives low next one goes left calling it no way let him cook top corner again"
        .split(' ')

/** Writes lines as a large channel has them: short ones, most with moving emotes. The same ones in every run. */
internal class BusyRows {
    private val random = Random(SEED)
    private var written = 0

    private val emotes = List(EMOTES, ::emote)
    private val people =
        List(PEOPLE) { index ->
            val color = Colors[index % Colors.size]
            val badge = ChatBadge("made$index", null, picture("badge${index % BADGES}", BADGE_SIZE, BADGE_SIZE))
            ChatAuthor(
                id = "$index",
                login = "viewer$index",
                name = "viewer$index",
                color = ChatColor(color, color),
                badges = if (random.nextDouble() < SHARE_WITH_BADGE) listOf(badge) else emptyList(),
            )
        }

    @Synchronized
    fun next(count: Int): List<ChatRow> = List(count) { row(written++) }

    private fun row(number: Int): ChatRow {
        val row =
            ChatRow(
                id = "busy$number",
                kind = ChatRowKind.MESSAGE,
                sentAt = Clock.System.now(),
                author = people.random(random),
                pieces = pieces(),
            )
        return when {
            number % DELETED_EVERY == DELETED_EVERY - 1 -> {
                row.copy(pieces = emptyList(), deleted = true)
            }

            number % HIGHLIGHT_EVERY == HIGHLIGHT_EVERY - 1 -> {
                row.copy(highlight = HighlightType.FIRST_MESSAGE, heading = "First message")
            }

            number % REPLY_EVERY == REPLY_EVERY - 1 -> {
                row.copy(reply = ChatReply(people.random(random).name, words()))
            }

            else -> {
                row
            }
        }
    }

    private fun pieces(): List<ChatPiece> =
        buildList {
            val hasEmotes = random.nextDouble() < SHARE_WITH_EMOTES
            val hasWords = !hasEmotes || random.nextBoolean()
            if (hasWords) add(ChatPiece.Text(words()))
            if (!hasEmotes) return@buildList
            repeat(random.nextInt(1, MOST_EMOTES + 1)) {
                if (isNotEmpty()) add(ChatPiece.Text(" "))
                add(emotes.random(random))
            }
        }

    private fun words() = List(random.nextInt(1, MOST_WORDS + 1)) { Words.random(random) }.joinToString(" ")

    private fun emote(index: Int): ChatPiece.Emote {
        val isStill = index % STILL_EVERY == 0
        val file = index % if (isStill) STILL_FILES else MOVING_FILES
        val name = if (isStill) "still$file" else "moving$file"
        // Each is a picture of its own to the app, though some are the same file.
        val picture = picture(name, Wide[file] ?: EMOTE_SIZE, EMOTE_SIZE, "?$index")
        return ChatPiece.Emote("$index", name, EmoteProvider.SEVENTV, EmoteScope.CHANNEL, picture, animated = !isStill)
    }

    private fun picture(
        name: String,
        width: Int,
        height: Int,
        end: String = "",
    ) = ChatPicture(
        width,
        height,
        Scales.map { EmoteImage(it, "$BUSY_PICTURES${name}_${height * it}.webp$end") },
    )
}
