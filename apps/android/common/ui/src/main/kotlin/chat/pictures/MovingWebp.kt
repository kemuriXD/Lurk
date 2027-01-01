package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode

private const val TAG_SIZE = 4
private const val CHUNK_HEAD = 8
private const val FILE_HEAD = 12
private const val FRAME_HEAD = 16
private const val CANVAS_HEAD = 10

// Where things are in the head of a frame.
private const val FRAME_WIDTH = 6
private const val FRAME_HEIGHT = 9
private const val FRAME_DELAY = 12
private const val FRAME_FLAGS = 15
private const val TOP = 3

private const val CLEARED_AFTER = 1
private const val REPLACES = 2
private const val HAS_ALPHA = 0x10

/**
 * A moving WebP. Android plays one by itself only from version 9 on, and then each on a clock of its own. So this takes
 * the file apart, has the system decode every piece as if it were a still picture, and puts them together.
 */
internal class MovingWebp private constructor(
    private val file: ByteArray,
    override val width: Int,
    override val height: Int,
    private val frames: List<Frame>,
) : Frames {
    private class Frame(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val delay: Int,
        val isClearedAfter: Boolean,
        val replaces: Boolean,
        val chunks: List<Chunk>,
    )

    override val delays = frames.map { shownFor(it.delay) }

    override fun play(each: (index: Int, picture: Bitmap) -> Boolean) {
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val over = Paint()
        val instead = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
        for ((index, frame) in frames.withIndex()) {
            val still = stillOf(frame)
            // One that can't be read leaves what was there before.
            BitmapFactory.decodeByteArray(still, 0, still.size)?.let {
                canvas.drawBitmap(it, frame.x.toFloat(), frame.y.toFloat(), if (frame.replaces) instead else over)
                it.recycle()
            }
            if (!each(index, picture)) return
            if (frame.isClearedAfter) canvas.clear(frame.x, frame.y, frame.width, frame.height)
        }
    }

    /** A file of its own around the chunks of one frame. */
    private fun stillOf(frame: Frame): ByteArray {
        val needsHead = frame.chunks.any { it.tag == "ALPH" }
        val head = if (needsHead) CHUNK_HEAD + CANVAS_HEAD else 0
        val still = ByteArray(FILE_HEAD + head + frame.chunks.sumOf { it.whole })
        still.putTag(0, "RIFF")
        still.putNumber(TAG_SIZE, still.size - CHUNK_HEAD, bytes = 4)
        still.putTag(CHUNK_HEAD, "WEBP")
        if (needsHead) {
            still.putTag(FILE_HEAD, "VP8X")
            still.putNumber(FILE_HEAD + TAG_SIZE, CANVAS_HEAD, bytes = 4)
            val body = FILE_HEAD + CHUNK_HEAD
            still[body] = HAS_ALPHA.toByte()
            still.putNumber(body + TAG_SIZE, frame.width - 1, bytes = 3)
            still.putNumber(body + TAG_SIZE + TOP, frame.height - 1, bytes = 3)
        }
        var at = FILE_HEAD + head
        frame.chunks.forEach {
            // The last one may lack its filling byte.
            file.copyInto(still, at, it.start, minOf(it.start + it.whole, file.size))
            at += it.whole
        }
        return still
    }

    companion object {
        /** Null for anything but a moving WebP. */
        fun read(file: ByteArray): MovingWebp? {
            val isWebp = file.size >= FILE_HEAD && file.hasTag(0, "RIFF") && file.hasTag(CHUNK_HEAD, "WEBP")
            val chunks = if (isWebp) file.chunks(FILE_HEAD, file.size) else emptyList()
            return chunks.firstOrNull { it.tag == "VP8X" && it.size >= CANVAS_HEAD }?.let { read(file, chunks, it) }
        }

        private fun read(
            file: ByteArray,
            chunks: List<Chunk>,
            canvas: Chunk,
        ): MovingWebp? {
            val width = file.number(canvas.body + TAG_SIZE, bytes = 3) + 1
            val height = file.number(canvas.body + TAG_SIZE + TOP, bytes = 3) + 1
            if (!isSize(width, height)) return null
            val frames =
                chunks
                    .filter { it.tag == "ANMF" && it.size > FRAME_HEAD }
                    .take(mostFrames(width, height))
                    .map { frameIn(file, it) }
                    .filter { it.x + it.width <= width && it.y + it.height <= height && it.chunks.isNotEmpty() }
            return MovingWebp(file, width, height, frames).takeIf { frames.isNotEmpty() }
        }

        private fun frameIn(
            file: ByteArray,
            chunk: Chunk,
        ): Frame {
            val at = chunk.body
            val flags = file[at + FRAME_FLAGS].toInt()
            return Frame(
                // Places are stored in steps of two.
                x = file.number(at, bytes = 3) * 2,
                y = file.number(at + TOP, bytes = 3) * 2,
                width = file.number(at + FRAME_WIDTH, bytes = 3) + 1,
                height = file.number(at + FRAME_HEIGHT, bytes = 3) + 1,
                delay = file.number(at + FRAME_DELAY, bytes = 3),
                isClearedAfter = flags and CLEARED_AFTER != 0,
                replaces = flags and REPLACES != 0,
                chunks =
                    file.chunks(at + FRAME_HEAD, at + chunk.size).filter {
                        it.tag == "ALPH" || it.tag == "VP8 " || it.tag == "VP8L"
                    },
            )
        }
    }
}

/** A part of the file: its tag, its size, and the [size] bytes of its [body]. */
private class Chunk(
    val tag: String,
    val start: Int,
    val size: Int,
) {
    val body: Int get() = start + CHUNK_HEAD

    /** With its head, and the byte that fills it up to an even number. */
    val whole: Int get() = CHUNK_HEAD + size + size % 2
}

/** The chunks between [from] and [to], up to the first one that isn't all there. */
private fun ByteArray.chunks(
    from: Int,
    to: Int,
): List<Chunk> {
    val found = ArrayList<Chunk>()
    var at = from
    while (at + CHUNK_HEAD <= to) {
        val size = number(at + TAG_SIZE, bytes = 4)
        if (size < 0 || size > to - at - CHUNK_HEAD) break
        found += Chunk(String(this, at, TAG_SIZE, Charsets.ISO_8859_1), at, size)
        at = found.last().start + found.last().whole
    }
    return found
}

private fun ByteArray.hasTag(
    at: Int,
    tag: String,
): Boolean = tag.indices.all { this[at + it] == tag[it].code.toByte() }

private fun ByteArray.putTag(
    at: Int,
    tag: String,
) = tag.forEachIndexed { index, letter -> this[at + index] = letter.code.toByte() }

private fun ByteArray.putNumber(
    at: Int,
    number: Int,
    bytes: Int,
) = repeat(bytes) { this[at + it] = (number shr (it * Byte.SIZE_BITS)).toByte() }

/** The number in the [bytes] from [at] on, the smallest part first. */
internal fun ByteArray.number(
    at: Int,
    bytes: Int,
): Int = (0 until bytes).sumOf { this[at + it].toUByte().toInt() shl (it * Byte.SIZE_BITS) }

private fun Canvas.clear(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
) {
    save()
    clipRect(x, y, x + width, y + height)
    drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
    restore()
}
