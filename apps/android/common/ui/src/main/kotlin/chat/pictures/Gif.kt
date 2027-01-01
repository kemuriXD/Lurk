package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.graphics.Bitmap

private const val HEAD = 13
private const val SCREEN_WIDTH = 6
private const val SCREEN_HEIGHT = 8
private const val SCREEN_FLAGS = 10

private const val EXTENSION = 0x21
private const val CONTROL = 0xF9
private const val CONTROL_SIZE = 4
private const val IMAGE = 0x2C
private const val IMAGE_HEAD = 9

private const val HAS_COLORS = 0x80
private const val COLORS_SIZE = 0x07
private const val INTERLACED = 0x40
private const val COLOR_BYTES = 3

private const val HAS_CLEAR_COLOR = 1
private const val AFTER_MASK = 7
private const val CLEARED_AFTER = 2
private const val PUT_BACK_AFTER = 3

/** Delays are stored in hundredths of a second. */
private const val DELAY_MILLIS = 10

private const val OPAQUE = 0xFF shl 24

/** A GIF, moving or not. Android's own reader of moving ones is gone from the newer versions' public parts. */
internal class Gif private constructor(
    private val file: ByteArray,
    override val width: Int,
    override val height: Int,
    private val frames: List<Frame>,
) : Frames {
    /** What comes before a frame and says how it is shown. */
    private class Control(
        val delay: Int = 0,
        val after: Int = 0,
        val clearColor: Int = -1,
    )

    private class Frame(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val isInterlaced: Boolean,
        /** Where its colours are in the file, and how many. */
        val colorsAt: Int,
        val colors: Int,
        val control: Control,
        val dataAt: Int,
    )

    override val delays = frames.map { shownFor(it.control.delay) }

    override fun play(each: (index: Int, picture: Bitmap) -> Boolean) {
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        for ((index, frame) in frames.withIndex()) {
            val before = if (frame.control.after == PUT_BACK_AFTER) pixels.copyOf() else null
            draw(frame, pixels)
            picture.setPixels(pixels, 0, width, 0, 0, width, height)
            if (!each(index, picture)) return
            before?.copyInto(pixels)
            if (frame.control.after == CLEARED_AFTER && frame.x < width) {
                for (y in frame.y until minOf(frame.y + frame.height, height)) {
                    pixels.fill(0, y * width + frame.x, y * width + minOf(frame.x + frame.width, width))
                }
            }
        }
    }

    private fun draw(
        frame: Frame,
        pixels: IntArray,
    ) {
        val numbers = ByteArray(frame.width * frame.height)
        val known = unpackGif(file, frame.dataAt, numbers)
        val colors =
            IntArray(frame.colors) {
                val at = frame.colorsAt + it * COLOR_BYTES
                // Red comes first.
                OPAQUE or (Integer.reverseBytes(file.number(at, COLOR_BYTES)) ushr Byte.SIZE_BITS)
            }
        val rows = if (frame.isInterlaced) interlacedRows(frame.height) else null
        for (at in 0 until known) {
            val x = frame.x + at % frame.width
            val row = at / frame.width
            val y = frame.y + (rows?.get(row) ?: row)
            val number = numbers[at].toUByte().toInt()
            val isSeen = number != frame.control.clearColor && number < colors.size
            if (isSeen && x < width && y < height) pixels[y * width + x] = colors[number]
        }
    }

    companion object {
        /** Null for anything but a GIF with at least one frame. */
        fun read(file: ByteArray): Gif? {
            if (file.size < HEAD || String(file, 0, COLOR_BYTES, Charsets.ISO_8859_1) != "GIF") return null
            val width = file.number(SCREEN_WIDTH, bytes = 2)
            val height = file.number(SCREEN_HEIGHT, bytes = 2)
            val frames = if (isSize(width, height)) Reader(file).frames(mostFrames(width, height)) else emptyList()
            return Gif(file, width, height, frames).takeIf { frames.isNotEmpty() }
        }
    }

    /** Walks through the file once, up to its end or to where it makes no sense any more. */
    private class Reader(
        private val file: ByteArray,
    ) {
        private val colors = colorsIn(file[SCREEN_FLAGS].toInt())
        private var at = HEAD + colors * COLOR_BYTES
        private var control = Control()

        fun frames(most: Int): List<Frame> {
            val found = ArrayList<Frame>()
            var goesOn = true
            while (goesOn && at < file.size && found.size < most) {
                when (file[at++].toUByte().toInt()) {
                    EXTENSION -> extension()
                    IMAGE -> goesOn = image()?.let(found::add) ?: false
                    else -> goesOn = false
                }
            }
            return found
        }

        private fun colorsIn(flags: Int): Int = if (flags and HAS_COLORS == 0) 0 else 2 shl (flags and COLORS_SIZE)

        private fun extension() {
            val isControl = at + 1 + CONTROL_SIZE < file.size && file[at].toUByte().toInt() == CONTROL
            at++
            if (isControl) {
                val flags = file[at + 1].toInt()
                control =
                    Control(
                        delay = file.number(at + 2, bytes = 2) * DELAY_MILLIS,
                        after = flags shr 2 and AFTER_MASK,
                        clearColor =
                            if (flags and HAS_CLEAR_COLOR == 0) -1 else file[at + CONTROL_SIZE].toUByte().toInt(),
                    )
            }
            skipBlocks()
        }

        private fun image(): Frame? {
            if (at + IMAGE_HEAD >= file.size) return null
            val head = at
            val flags = file[head + IMAGE_HEAD - 1].toInt()
            val own = colorsIn(flags)
            at += IMAGE_HEAD
            val frame =
                Frame(
                    x = file.number(head, bytes = 2),
                    y = file.number(head + 2, bytes = 2),
                    width = file.number(head + 4, bytes = 2),
                    height = file.number(head + 6, bytes = 2),
                    isInterlaced = flags and INTERLACED != 0,
                    colorsAt = if (own > 0) at else HEAD,
                    colors = if (own > 0) own else colors,
                    control = control,
                    dataAt = at + own * COLOR_BYTES,
                )
            control = Control()
            at = frame.dataAt + 1
            skipBlocks()
            val hasColors = frame.colorsAt + frame.colors * COLOR_BYTES <= file.size
            return frame.takeIf { isSize(it.width, it.height) && hasColors && it.dataAt < file.size }
        }

        private fun skipBlocks() {
            while (at < file.size) {
                val size = file[at++].toUByte().toInt()
                if (size == 0) return
                at += size
            }
        }
    }
}

/** Every eighth row comes first, then the ones between them. */
private val Passes = listOf(0 to 8, 4 to 8, 2 to 4, 1 to 2)

private fun interlacedRows(height: Int): IntArray =
    Passes.flatMap { (first, step) -> (first until height step step).toList() }.toIntArray()
