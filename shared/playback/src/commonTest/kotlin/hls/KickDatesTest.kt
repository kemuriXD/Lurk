package io.github.kemurixd.lurk.playback.hls

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val PLAYLIST = "https://playlists.example/v1/playlist/1080p60.m3u8?sig=signature1"
private const val OTHER_QUALITY = "https://playlists.example/v1/playlist/720p60.m3u8?sig=signature1"

/** Made-up playlists with the mistakes that were seen in recorded ones. */
@Suppress("MagicNumber", "TooManyFunctions")
class KickDatesTest {
    private val start = Instant.parse("2026-11-07T16:20:28.531Z")
    private val dates = KickDates()

    /** A piece of [length] seconds that is dated [date] seconds after [start]. */
    private class Piece(
        val date: Double,
        val length: Double,
        val afterBreak: Boolean = false,
    )

    private fun playlist(
        first: Int,
        vararg pieces: Piece,
    ) = buildString {
        append("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:$first\n")
        pieces.forEachIndexed { index, piece ->
            if (piece.afterBreak) append("#EXT-X-DISCONTINUITY\n")
            append("#EXT-X-PROGRAM-DATE-TIME:${start + piece.date.seconds}\n#EXTINF:${piece.length},live\n")
            append("https://pieces.example/v1/segment/${first + index}.ts\n")
        }
    }

    private fun assertDates(
        text: String,
        vararg expected: Double,
        address: String = PLAYLIST,
    ) {
        val found = dates.corrected(text, address).lines().filter { it.startsWith("#EXT-X-PROGRAM-DATE-TIME:") }
        assertEquals(expected.map { after(it.seconds) }, found.map { it.substringAfter("TIME:") }.map(Instant::parse))
    }

    private fun after(time: Duration) = start + time

    @Test
    fun rightDatesStayAsTheyAreLetterForLetter() {
        val one = playlist(500, Piece(0.0, 2.0), Piece(2.0, 1.2), Piece(3.2, 2.0))
        val two = playlist(501, Piece(2.0, 1.2), Piece(3.2, 2.0), Piece(5.2, 0.9), Piece(6.1, 2.0))

        assertEquals(one, dates.corrected(one, PLAYLIST))
        assertEquals(two, dates.corrected(two, PLAYLIST))
    }

    /** With two new pieces in one answer, Kick counts on from the first by the length of another piece. */
    @Test
    fun aSecondNewPieceFollowsOnTheFirst() {
        assertDates(playlist(500, Piece(0.0, 2.0)), 0.0)
        assertDates(playlist(500, Piece(0.0, 2.0), Piece(2.0, 2.0), Piece(2.9, 1.5)), 0.0, 2.0, 4.0)
    }

    /** Every piece after a mistake has it too, and the next mistake comes on top. */
    @Test
    fun mistakesDoNotAddUp() {
        assertDates(playlist(500, Piece(0.0, 2.0)), 0.0)
        assertDates(playlist(500, Piece(0.0, 2.0), Piece(2.0, 2.0), Piece(2.9, 1.5)), 0.0, 2.0, 4.0)
        assertDates(playlist(502, Piece(2.9, 1.5), Piece(4.4, 2.0)), 4.0, 5.5)
        assertDates(playlist(503, Piece(4.4, 2.0), Piece(6.4, 1.0), Piece(7.9, 2.0)), 5.5, 7.5, 8.5)
        assertDates(playlist(505, Piece(7.9, 2.0)), 8.5)
    }

    /** The first playlist of a session was always right, but nothing says that it must be. */
    @Test
    fun aMistakeInTheFirstPlaylistIsFoundToo() {
        assertDates(playlist(500, Piece(0.0, 2.0), Piece(1.0, 2.0)), 0.0, 2.0)
    }

    @Test
    fun aRealBreakKeepsItsDates() {
        assertDates(playlist(500, Piece(0.0, 2.0), Piece(5.0, 2.0, afterBreak = true)), 0.0, 5.0)
        assertDates(playlist(501, Piece(5.0, 2.0, afterBreak = true), Piece(67.0, 2.0)), 5.0, 67.0)
    }

    /** After a long wait none of the known pieces is left. What was wrong before is still wrong in there. */
    @Test
    fun aGapInWhatWasSeenKeepsTheCorrection() {
        assertDates(playlist(500, Piece(0.0, 2.0), Piece(1.0, 2.0)), 0.0, 2.0)
        assertDates(playlist(520, Piece(39.0, 2.0), Piece(41.0, 2.0)), 40.0, 42.0)
    }

    /** Each quality has a playlist of its own at the service, with mistakes of its own. */
    @Test
    fun everyPlaylistCountsForItself() {
        assertDates(playlist(500, Piece(0.0, 2.0), Piece(1.0, 2.0)), 0.0, 2.0)
        assertDates(playlist(501, Piece(2.0, 2.0), Piece(4.0, 2.0)), 2.0, 4.0, address = OTHER_QUALITY)
        assertDates(playlist(501, Piece(1.0, 2.0), Piece(3.0, 2.0)), 2.0, 4.0)
    }

    /** Lengths and dates are rounded on their own, which is no mistake. */
    @Test
    fun roundingIsLeftAlone() {
        val text = playlist(500, Piece(0.0, 1.967), Piece(1.966, 1.967), Piece(3.934, 2.0))

        assertEquals(text, dates.corrected(text, PLAYLIST))
    }

    @Test
    fun whatCannotBeReadStaysAsItIs() {
        val master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\n$PLAYLIST\n"
        val undated = "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:5\n#EXTINF:2.000,live\nhttps://pieces.example/5.ts\n"
        val unnumbered = playlist(500, Piece(0.0, 2.0), Piece(1.0, 2.0)).replace("#EXT-X-MEDIA-SEQUENCE:500\n", "")

        for (text in listOf("", "<html>Welcome</html>", master, undated, unnumbered)) {
            assertEquals(text, dates.corrected(text, PLAYLIST))
        }
    }

    @Test
    fun lineEndsStay() {
        val text = playlist(500, Piece(0.0, 2.0), Piece(1.0, 2.0)).replace("\n", "\r\n")
        val right = playlist(500, Piece(0.0, 2.0), Piece(2.0, 2.0)).replace("\n", "\r\n")

        assertEquals(right, dates.corrected(text, PLAYLIST))
    }
}
