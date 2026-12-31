package io.github.kemurixd.lurk.android.common.app.player

import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import io.github.kemurixd.lurk.feature.testing.testStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a window shows of the player, also on the way back to the lists. */
class ShownStreamTest {
    private val shown = ShownStream()

    private fun watching(
        channel: String = "mossback",
        view: WatchView = WatchView.PLAYING,
    ) = WatchUiState(stream = testStream(Platform.TWITCH, channel, displayName = channel), view = view)

    @Test
    fun aClosedStreamIsStillShownOnTheWayBack() {
        shown.opens()
        assertTrue(shown.show(watching()))
        assertFalse(shown.show(WatchUiState()))
        assertEquals(
            "mossback",
            shown.state
                ?.stream
                ?.displayName,
        )
    }

    @Test
    fun itIsClosedOnlyOnceAndNotBeforeItWasOn() {
        shown.opens()
        assertTrue(shown.show(WatchUiState()))
        shown.show(watching())
        assertFalse(shown.show(WatchUiState()))
        assertTrue(shown.show(WatchUiState()))
    }

    @Test
    fun aNewOneShowsNothingOfTheOneBefore() {
        shown.opens()
        shown.show(watching())
        shown.hasPicture = true
        assertTrue(shown.hasVideo)
        val before = shown.id

        shown.opens()
        assertNull(shown.state)
        assertFalse(shown.hasPicture)
        shown.show(watching())
        assertNotEquals("the same channel again", before, shown.id)
        assertFalse(shown.hasPicture)
    }

    @Test
    fun anotherChannelHasNoPictureYet() {
        shown.opens()
        shown.show(watching())
        shown.hasPicture = true
        shown.show(watching("another"))
        assertFalse(shown.hasPicture)
    }

    @Test
    fun aStreamThatIsOverShowsItsPreviewAndNoVideo() {
        shown.opens()
        shown.show(watching())
        shown.hasPicture = true
        listOf(WatchView.ENDED, WatchView.WONT_PLAY).forEach {
            shown.show(watching(view = it))
            assertFalse(shown.hasVideo)
        }
    }
}
