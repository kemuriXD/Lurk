package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/** Anything larger isn't an emote, and would take more memory to draw up than a small device has to spare. */
internal const val MOST_PIXELS = 2048 * 2048
private const val MOST_FRAMES = 3_000

/** In all frames of one picture, so that a file made to keep the device busy doesn't. */
private const val MOST_PIXELS_IN_ALL = 256L * 1024 * 1024

/** Browsers show frames that want to be this short for a tenth of a second, and the pictures are made for browsers. */
private const val TOO_SHORT_MILLIS = 10
private const val USUAL_MILLIS = 100

internal fun shownFor(millis: Int): Int = if (millis <= TOO_SHORT_MILLIS) USUAL_MILLIS else millis

/** A picture taken apart. The files come from the internet: whatever can't be read in one is left out. */
internal interface Frames {
    val width: Int
    val height: Int

    /** How long each frame stays, in milliseconds. A still picture has one. */
    val delays: List<Int>

    /**
     * Puts the frames together, one after the other, and gives each to [each] as it is seen. It is always the same
     * bitmap, so what is to last has to be copied. Ends early once [each] returns false.
     */
    fun play(each: (index: Int, picture: Bitmap) -> Boolean)
}

/** Takes the picture in [file] apart, or returns null when there is none in it. */
internal fun framesOf(file: ByteArray): Frames? = MovingWebp.read(file) ?: Gif.read(file) ?: StillPicture.read(file)

/** Whatever the system can read by itself. */
internal class StillPicture private constructor(
    private val file: ByteArray,
    override val width: Int,
    override val height: Int,
) : Frames {
    override val delays = listOf(USUAL_MILLIS)

    override fun play(each: (index: Int, picture: Bitmap) -> Boolean) {
        BitmapFactory.decodeByteArray(file, 0, file.size)?.let { each(0, it) }
    }

    companion object {
        fun read(file: ByteArray): StillPicture? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(file, 0, file.size, bounds)
            return StillPicture(file, bounds.outWidth, bounds.outHeight).takeIf { isSize(it.width, it.height) }
        }
    }
}

internal fun isSize(
    width: Int,
    height: Int,
): Boolean = width > 0 && height > 0 && width.toLong() * height <= MOST_PIXELS

internal fun mostFrames(
    width: Int,
    height: Int,
): Int = minOf(MOST_FRAMES.toLong(), MOST_PIXELS_IN_ALL / (width.toLong() * height)).toInt()
