package io.github.kemurixd.lurk.apple

import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val NUMBER = "#EXT-X-MEDIA-SEQUENCE:"
private const val BREAK = "#EXT-X-DISCONTINUITY"

/** Lengths and dates are rounded on their own, so they may differ by this much, in seconds. */
private const val ROUNDING = 0.005

/** A mistake is as big as two pieces differ in length, at most. More than this, in seconds, is a real gap. */
private const val LONGEST_MISTAKE = 6.0

/**
 * Puts the dates in Kick's playlists right, for one playback session.
 *
 * When two or more pieces are new since the last answer, Kick dates the later ones by the length of another piece. All
 * dates after that are off by the same, and the mistakes add up for as long as the playlist is asked for. On channels
 * with uneven pieces they were 20 s too old after an hour, or 7 s too new after six minutes. The lengths are right, and
 * so are the dates in a playlist that is asked for the first time. So the dates are counted on from there.
 */
internal class KickDates {
    private class Piece(
        val number: Long,
        /** As Kick says. */
        val given: Instant,
        val length: Double,
        val right: Instant,
    )

    /** The pieces of the last answer by the playlist's address. Every quality has its own, with its own mistakes. */
    private val known = mutableMapOf<String, List<Piece>>()

    /** The playlist [text] from [address] with the right dates. Anything else comes back as it is. */
    fun corrected(
        text: String,
        address: String,
    ): String {
        val lines = text.split('\n')
        val before = known[address].orEmpty()
        val pieces = mutableListOf<Piece>()
        var number = lines.firstNotNullOfOrNull { it.after(NUMBER)?.toLongOrNull() } ?: return text
        var dateLine = -1
        var length = 0.0
        var afterBreak = false
        val result = lines.toMutableList()
        lines.forEachIndexed { index, line ->
            when {
                line.startsWith(DATE) -> {
                    dateLine = index
                }

                line.startsWith(PIECE) -> {
                    length = pieceSeconds(line) ?: 0.0
                }

                line.trim() == BREAK -> {
                    afterBreak = true
                }

                line.isNotBlank() && !line.startsWith("#") -> {
                    val given = lines.getOrNull(dateLine)?.after(DATE)?.let(Instant::parseOrNull)
                    if (given != null) {
                        val last = pieces.lastOrNull() ?: before.lastOrNull { it.number < number }
                        val right =
                            before.find { it.number == number }?.right ?: rightDate(number, given, afterBreak, last)
                        pieces += Piece(number, given, length, right)
                        if (right != given) result[dateLine] = DATE + right + if (line.endsWith('\r')) "\r" else ""
                    }
                    number++
                    dateLine = -1
                    afterBreak = false
                }
            }
        }
        if (pieces.isNotEmpty()) known[address] = pieces
        return result.joinToString("\n")
    }

    private fun rightDate(
        number: Long,
        given: Instant,
        afterBreak: Boolean,
        last: Piece?,
    ): Instant {
        if (last == null) return given
        val step = given - last.given
        val mistake = abs((step - last.length.seconds).inWholeMilliseconds) / 1000.0
        val isWrong = number == last.number + 1 && !afterBreak && mistake > ROUNDING && mistake < LONGEST_MISTAKE
        return last.right + if (isWrong) last.length.seconds else step
    }

    private fun String.after(tag: String): String? = if (startsWith(tag)) removePrefix(tag).trim() else null
}
