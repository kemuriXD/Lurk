package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class SheetTest {
    private val roomy = SheetLimits(bytes = 4_000_000, leastMillis = 20, onHardware = false)

    /** As many colours as frames, each for [delay]. */
    private class Colors(
        private val colors: List<Int>,
        delay: Int = 40,
        private val readable: Int = colors.size,
    ) : Frames {
        override val width = 40
        override val height = 40
        override val delays = List(colors.size) { delay }

        override fun play(each: (index: Int, picture: Bitmap) -> Boolean) {
            val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            for (index in 0 until readable) {
                picture.eraseColor(colors[index])
                if (!each(index, picture)) return
            }
        }
    }

    private val four = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.WHITE)

    private fun Sheet.colorOf(frame: Int): Int {
        val seen = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(seen), frame, Rect(0, 0, width, height), Paint())
        // The corners too, where a neighbour would show first.
        assertEquals(seen.getPixel(0, 0), seen.getPixel(width - 1, height - 1))
        return seen.getPixel(width / 2, height / 2)
    }

    @Test
    fun `every frame is found again at the size it is drawn`() {
        val sheet = checkNotNull(sheetOf(Colors(four), 28, 28, Look.MOVING, roomy))

        assertEquals(four, List(sheet.frames) { sheet.colorOf(it) })
        assertEquals(28 to 28, sheet.width to sheet.height)
    }

    @Test
    fun `the time says which frame is seen`() {
        val sheet = checkNotNull(sheetOf(Colors(four), 28, 28, Look.MOVING, roomy))

        assertEquals(listOf(0, 0, 1, 3, 0), listOf(0L, 39L, 40L, 159L, 160L).map(sheet::frameAt))
        assertEquals(40L, sheet.nextAfter(39))
        assertEquals(1_640L, sheet.nextAfter(1_600))
    }

    @Test
    fun `a long one loses frames in between and keeps its length`() {
        val many = Colors(List(200) { Color.rgb(it, 0, 0) })
        val tight = SheetLimits(bytes = 29 * 29 * 4 * 20, leastMillis = 20, onHardware = false)

        val sheet = checkNotNull(sheetOf(many, 28, 28, Look.MOVING, tight))

        assertEquals(20, sheet.frames)
        assertTrue("${sheet.bytes}", sheet.bytes <= tight.bytes)
        assertEquals(8_000L, sheet.nextAfter(7_999))
    }

    @Test
    fun `a fast one is slowed to what the device is to draw`() {
        val fast = Colors(List(10) { Color.rgb(it, 0, 0) }, delay = 20)
        val slow = SheetLimits(bytes = 4_000_000, leastMillis = 40, onHardware = false)

        assertEquals(5, sheetOf(fast, 28, 28, Look.MOVING, slow)?.frames)
    }

    @Test
    fun `memory for one is always there`() {
        val none = SheetLimits(bytes = 10, leastMillis = 20, onHardware = false)

        assertEquals(1, sheetOf(Colors(four), 28, 28, Look.MOVING, none)?.frames)
    }

    @Test
    fun `a still one shows its first frame`() {
        val sheet = checkNotNull(sheetOf(Colors(four), 28, 28, Look.STILL, roomy))

        assertEquals(1, sheet.frames)
        assertEquals(Color.RED, sheet.colorOf(0))
    }

    @Test
    fun `frames that can't be read are left out`() {
        assertEquals(2, sheetOf(Colors(four, readable = 2), 28, 28, Look.MOVING, roomy)?.frames)
        assertNull(sheetOf(Colors(four, readable = 0), 28, 28, Look.MOVING, roomy))
    }

    @Test
    fun `nothing can be made out of a blurred one`() {
        val frames = checkNotNull(framesOf(pictureFile("moving.webp")))
        val sharp = checkNotNull(sheetOf(frames, 48, 32, Look.STILL, roomy))
        val blurred = checkNotNull(sheetOf(frames, 48, 32, Look.BLURRED, roomy))

        assertTrue("${blurred.steepest()}", blurred.steepest() < sharp.steepest() / 3)
    }

    /** The largest difference between two pixels beside each other. */
    private fun Sheet.steepest(): Int {
        val seen = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(seen), 0, Rect(0, 0, width, height), Paint())
        return (1 until width).maxOf { x ->
            (0 until height).maxOf { y ->
                kotlin.math.abs(Color.alpha(seen.getPixel(x, y)) - Color.alpha(seen.getPixel(x - 1, y)))
            }
        }
    }
}
