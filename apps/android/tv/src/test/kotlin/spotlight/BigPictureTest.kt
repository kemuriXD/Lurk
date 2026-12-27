package io.github.kemurixd.lurk.android.tv.spotlight

import io.github.kemurixd.lurk.android.tv.channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** Which pictures lie on top of each other while one gives way to the next. */
class BigPictureTest {
    private val stack = PictureStack()

    private fun shown() = stack.pictures.map { it.stream.displayName }

    private fun name(index: Int) = channel(index).displayName

    @Test
    fun thePictureBeforeStaysUntilTheNextOneCoversIt() {
        stack.show(channel(0))
        stack.covered(stack.pictures.last())
        stack.show(channel(1))
        assertEquals(listOf(name(0), name(1)), shown())
        stack.covered(stack.pictures.last())
        assertEquals(listOf(name(1)), shown())
    }

    @Test
    fun aPictureThatWasNeverSeenIsNotKept() {
        stack.show(channel(0))
        stack.covered(stack.pictures.last())
        stack.show(channel(1))
        stack.show(channel(2))
        assertEquals(listOf(name(0), name(2)), shown())
    }

    @Test
    fun oneThatIsHalfSeenStaysUnderTheNext() {
        stack.show(channel(0))
        stack.covered(stack.pictures.last())
        stack.show(channel(1))
        stack.pictures.last().isAppearing = true
        stack.show(channel(2))
        assertEquals(listOf(name(0), name(1), name(2)), shown())
        // The one below may finish later than the one above it.
        stack.covered(stack.pictures[2])
        assertEquals(listOf(name(2)), shown())
    }

    @Test
    fun goingBackToTheOneBeforeShowsItAnew() {
        stack.show(channel(0))
        stack.covered(stack.pictures.last())
        stack.show(channel(1))
        stack.pictures.last().isAppearing = true
        stack.show(channel(0))
        assertEquals(listOf(name(0), name(1), name(0)), shown())
        assertEquals(
            3,
            stack.pictures
                .map { it.id }
                .toSet()
                .size,
        )
    }

    @Test
    fun newNumbersOfTheSameChannelAreTheSamePicture() {
        stack.show(channel(0))
        val picture = stack.pictures.single()
        stack.show(channel(0).copy(viewers = 3, thumbnailUrl = "https://pictures.invalid/9.jpg"))
        assertSame(picture, stack.pictures.single())
        assertEquals("https://pictures.invalid/9.jpg", picture.stream.thumbnailUrl)
    }
}
