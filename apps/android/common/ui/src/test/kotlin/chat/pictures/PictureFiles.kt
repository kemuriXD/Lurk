package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import org.junit.Assert.assertEquals
import kotlin.math.abs

/** The moving pictures in the tests, each with the frames another program makes of it, side by side. */
internal val MovingFiles =
    listOf("moving.webp", "moving_lossy.webp", "moving_keep.gif", "moving_clear.gif", "moving_back.gif")

internal fun pictureFile(name: String): ByteArray =
    checkNotNull(MovingWebpTest::class.java.getResourceAsStream("/pictures/$name")).readBytes()

internal fun framesIn(name: String): List<Bitmap> {
    val frames = checkNotNull(framesOf(pictureFile(name)))
    val seen = ArrayList<Bitmap>()
    frames.play { _, picture -> seen.add(picture.copy(Bitmap.Config.ARGB_8888, false)) }
    return seen
}

/** Compares with what the other program makes of it. [within] is how far a colour may be off. */
internal fun assertSameAsExpected(
    name: String,
    within: Int = 0,
) {
    val file = pictureFile("$name.png")
    val expected = BitmapFactory.decodeByteArray(file, 0, file.size)
    val seen = framesIn(name)
    assertEquals(name, expected.width / seen[0].width, seen.size)
    seen.forEachIndexed { index, frame ->
        for (y in 0 until frame.height) {
            for (x in 0 until frame.width) {
                val wanted = expected.getPixel(index * frame.width + x, y)
                val seenHere = frame.getPixel(x, y)
                check(isClose(wanted, seenHere, within)) {
                    "$name, frame $index at $x, $y: ${Integer.toHexString(
                        seenHere,
                    )} instead of ${Integer.toHexString(wanted)}"
                }
            }
        }
    }
}

/** What can't be seen has no colour. */
private fun isClose(
    one: Int,
    other: Int,
    within: Int,
): Boolean =
    abs(Color.alpha(one) - Color.alpha(other)) <= within &&
        (
            Color.alpha(one) == 0 || Color.alpha(other) == 0 ||
                listOf(Color::red, Color::green, Color::blue).all { abs(it(one) - it(other)) <= within }
        )
