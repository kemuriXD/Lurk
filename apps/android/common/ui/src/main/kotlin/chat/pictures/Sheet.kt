package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

/** Between two frames, so that none shows at the edge of another. */
private const val GAP = 1
private const val PIXEL_BYTES = 4

/** Below this the system's own way of handing pictures to the graphics chip is as good, and takes no file handles. */
private const val LEAST_HARDWARE_BYTES = 128 * 1024

/** How many pixels high a blurred picture is before it is drawn large again. */
private const val BLURRED_HEIGHT = 5

/** How much one picture may take, and how smooth it moves. */
internal class SheetLimits(
    val bytes: Int,
    /** No frame stays shorter than this. Ones in between are left out. */
    val leastMillis: Int,
    /** Whether the graphics chip may keep large ones. Nothing but a screen can draw them then. */
    val onHardware: Boolean,
)

/** Every frame of a picture side by side in one bitmap, at the size it is drawn. All that show the picture share it. */
internal class Sheet(
    private val bitmap: Bitmap,
    private val columns: Int,
    val width: Int,
    val height: Int,
    /** When each frame ends, in milliseconds from the start. */
    private val ends: IntArray,
) {
    val frames: Int get() = ends.size
    val isMoving: Boolean get() = frames > 1
    val bytes: Int = bitmap.width * bitmap.height * PIXEL_BYTES
    private val from = Rect()

    /** Which frame is seen at [now]. All pictures count from the same moment, so equal ones move together. */
    fun frameAt(now: Long): Int {
        if (!isMoving) return 0
        val at = (now % ends.last()).toInt()
        val found = ends.binarySearch(at)
        return if (found >= 0) found + 1 else -found - 1
    }

    /** When the frame after the one at [now] begins. */
    fun nextAfter(now: Long): Long = now - now % ends.last() + ends[frameAt(now)]

    fun draw(
        canvas: Canvas,
        frame: Int,
        into: Rect,
        paint: Paint,
    ) {
        val x = frame % columns * (width + GAP)
        val y = frame / columns * (height + GAP)
        from.set(x, y, x + width, y + height)
        canvas.drawBitmap(bitmap, from, into, paint)
    }
}

/** What is made of a picture's file. */
internal enum class Look {
    MOVING,
    STILL,

    /** Still, and too blurred to make out. */
    BLURRED,
}

/** Draws [frames] up at [width] by [height], or returns null when there was nothing to draw. */
internal fun sheetOf(
    frames: Frames,
    width: Int,
    height: Int,
    look: Look,
    limits: SheetLimits,
): Sheet? {
    val kept = if (look == Look.MOVING) keptFrames(frames.delays, width, height, limits) else listOf(0)
    val columns = columnsFor(kept.size, width, height)
    val rows = (kept.size + columns - 1) / columns
    val bitmap =
        Bitmap.createBitmap(columns * (width + GAP) - GAP, rows * (height + GAP) - GAP, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    val into = Rect()
    var done = 0
    frames.play { index, picture ->
        if (index == kept[done]) {
            val x = done % columns * (width + GAP)
            val y = done / columns * (height + GAP)
            into.set(x, y, x + width, y + height)
            canvas.drawSmall(if (look == Look.BLURRED) blurred(picture) else picture, into, paint)
            done++
        }
        done < kept.size
    }
    if (done == 0) return null
    val starts = frames.delays.runningFold(0, Int::plus)
    val ends = IntArray(done) { if (it + 1 < done) starts[kept[it + 1]] else starts.last() }
    return Sheet(onHardware(bitmap, limits), columns, width, height, ends)
}

/** The frames that fit: as far apart as the memory asks for, over the whole length. */
internal fun keptFrames(
    delays: List<Int>,
    width: Int,
    height: Int,
    limits: SheetLimits,
): List<Int> {
    val most = max(1, limits.bytes / ((width + GAP) * (height + GAP) * PIXEL_BYTES))
    val total = delays.sumOf(Int::toLong)
    val step = max(limits.leastMillis.toLong(), (total + most - 1) / most)
    val kept = ArrayList<Int>()
    var start = 0L
    var next = 0L
    delays.forEachIndexed { index, delay ->
        if (start >= next) {
            kept += index
            next = (start / step + 1) * step
        }
        start += delay
    }
    return kept
}

private fun columnsFor(
    frames: Int,
    width: Int,
    height: Int,
): Int = ceil(sqrt(frames * height.toDouble() / width)).toInt().coerceIn(1, frames)

/** Halves it first as often as it takes, because drawing something much smaller at once leaves out pixels. */
private fun Canvas.drawSmall(
    picture: Bitmap,
    into: Rect,
    paint: Paint,
) {
    var small = picture
    while (small.width >= into.width() * 2 && small.height >= into.height() * 2) {
        small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
    }
    drawBitmap(small, null, into, paint)
}

private fun blurred(picture: Bitmap): Bitmap {
    val width = max(2, BLURRED_HEIGHT * picture.width / picture.height)
    val small = Bitmap.createBitmap(width, BLURRED_HEIGHT, Bitmap.Config.ARGB_8888)
    Canvas(small).drawSmall(picture, Rect(0, 0, width, BLURRED_HEIGHT), Paint(Paint.FILTER_BITMAP_FLAG))
    return small
}

private fun onHardware(
    bitmap: Bitmap,
    limits: SheetLimits,
): Bitmap {
    val isWorthIt = limits.onHardware && bitmap.byteCount >= LEAST_HARDWARE_BYTES
    // Up to 8.1 it needs the thread that draws, which has better things to do.
    if (!isWorthIt || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return bitmap
    return bitmap.copy(Bitmap.Config.HARDWARE, false)?.also { bitmap.recycle() } ?: bitmap
}
