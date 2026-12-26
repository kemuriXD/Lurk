package io.github.kemurixd.lurk.android.common.app.player

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class LiveEdgeTest {
    private val edge = LiveEdge()

    @Test
    fun theBufferHasToLastUntilTheNextPlaylist() {
        assertNull(edge.nearest)

        // The newest segment is 1 s old now and 7 s old when the next playlist comes, and that one takes a moment.
        edge.onPlaylist(age = 1.seconds, every = 6.seconds)

        assertEquals(8.seconds, edge.nearest)
    }

    @Test
    fun aClockThatIsWrongCountsTheSame() {
        // The device is 7 s ahead: everything looks 7 s older, the edge as well.
        edge.onPlaylist(age = 8.seconds, every = 6.seconds)

        assertEquals(15.seconds, edge.nearest)
    }

    @Test
    fun aLateSegmentCountsForAFewPlaylists() {
        edge.onPlaylist(age = 1.seconds, every = 6.seconds)
        edge.onPlaylist(age = 3.seconds, every = 6.seconds)
        repeat(4) { edge.onPlaylist(age = 1.seconds, every = 6.seconds) }
        assertEquals(10.seconds, edge.nearest)

        edge.onPlaylist(age = 1.seconds, every = 6.seconds)

        assertEquals(8.seconds, edge.nearest)
    }

    @Test
    fun anotherStreamStartsOver() {
        edge.onPlaylist(age = 1.seconds, every = 6.seconds)

        edge.reset()

        assertNull(edge.nearest)
    }
}
