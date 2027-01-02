package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 35], application = Application::class)
class MovingWebpTest {
    @Test
    fun `puts the frames together`() = assertSameAsExpected("moving.webp")

    /** With loss, the see-through parts are stored apart from the colours. */
    @Test
    fun `puts frames with loss together`() = assertSameAsExpected("moving_lossy.webp", within = 3)

    @Test
    fun `knows how long each frame stays`() {
        val frames = checkNotNull(MovingWebp.read(pictureFile("moving.webp")))

        // The last one wants no time at all, which browsers make a tenth of a second.
        assertEquals(listOf(40, 60, 40, 100, 40, 100), frames.delays)
        assertEquals(48 to 32, frames.width to frames.height)
    }

    @Test
    fun `is for moving WebP only`() {
        assertNull(MovingWebp.read(pictureFile("moving_keep.gif")))
        assertNull(MovingWebp.read(ByteArray(0)))
    }

    @Test
    fun `a file cut off shows the frames that are there`() {
        val file = pictureFile("moving.webp")

        val frames = checkNotNull(MovingWebp.read(file.copyOf(file.size - 20)))

        assertEquals(5, frames.delays.size)
    }

    @Test
    fun `no cut and no wrong byte brings it down`() {
        MovingFiles.forEach { name ->
            val file = pictureFile(name)
            for (size in 0 until file.size step 7) playAll(file.copyOf(size))
            for (at in file.indices step 5) {
                listOf(0, 0x7F, 0xFF).forEach { wrong -> playAll(file.copyOf().also { it[at] = wrong.toByte() }) }
            }
        }
    }

    private fun playAll(file: ByteArray) {
        framesOf(file)?.play { _, picture -> picture.width > 0 }
    }

    @Test
    fun `a still picture has one frame`() {
        val frames = framesOf(pictureFile("moving.webp.png"))

        assertNotNull(frames)
        assertEquals(1, checkNotNull(frames).delays.size)
    }

    @Test
    fun `nothing comes of what is no picture`() {
        assertNull(framesOf("<html>not found</html>".toByteArray()))
        assertNull(framesOf(ByteArray(0)))
    }

    @Test
    fun `one that claims to be huge is left alone`() {
        val file = pictureFile("moving.webp")
        // The width and height of the canvas.
        for (at in 24..29) file[at] = 0xFF.toByte()

        assertNull(MovingWebp.read(file))
        assertTrue(isSize(2048, 2048))
    }
}
