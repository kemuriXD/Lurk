package io.github.kemurixd.lurk.android.common.ui.chat

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Spanned
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.ForegroundColorSpan
import android.text.style.LineHeightSpan
import android.text.style.MetricAffectingSpan
import android.text.style.ReplacementSpan
import android.text.style.UpdateAppearance
import io.github.kemurixd.lurk.core.model.PaintFunction
import io.github.kemurixd.lurk.core.model.PaintStop
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import io.github.kemurixd.lurk.core.model.Paint as NamePaint

/** What stands for a picture in the text. */
internal const val PICTURE = '\uFFFC'

/** Keeps room for a picture, which the row draws itself: so a picture that moves doesn't touch the text. */
internal class RoomSpan(
    val width: Int,
    val height: Int,
) : ReplacementSpan() {
    // The height of the line is up to EvenLines.
    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        metrics: Paint.FontMetricsInt?,
    ): Int = width

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) = Unit
}

/** Makes each line as high as the highest thing in it, with everything centred on [middle]. */
internal class EvenLines(
    private val lineHeight: Int,
    /** From the baseline to the middle of the text, which is above it and so below 0. */
    private val middle: Int,
) : LineHeightSpan {
    override fun chooseHeight(
        text: CharSequence,
        start: Int,
        end: Int,
        spanstartv: Int,
        lineHeight: Int,
        metrics: Paint.FontMetricsInt,
    ) {
        val rooms = (text as Spanned).getSpans(start, end, RoomSpan::class.java)
        val height = rooms.fold(this.lineHeight) { most, room -> max(most, room.height) }
        metrics.ascent = middle - height / 2
        metrics.descent = metrics.ascent + height
        metrics.top = metrics.ascent
        metrics.bottom = metrics.descent
    }
}

/** Another font and colour, and with [size] another size. */
internal class FontSpan(
    private val font: Typeface,
    private val color: Int,
    private val size: Float = 0f,
) : MetricAffectingSpan() {
    override fun updateMeasureState(paint: TextPaint) {
        paint.typeface = font
        if (size > 0) paint.textSize = size
    }

    override fun updateDrawState(paint: TextPaint) {
        updateMeasureState(paint)
        paint.color = color
    }
}

/** Marks the name of who wrote a line. */
internal class NameSpan :
    CharacterStyle(),
    UpdateAppearance {
    override fun updateDrawState(paint: TextPaint) = Unit
}

/** Text that leads to [url]. */
internal class LinkSpan(
    val url: String,
    color: Int,
) : ForegroundColorSpan(color)

/** The viewer's own name, in a box. It isn't broken over two lines. */
internal class ChipSpan(
    private val font: Typeface,
    private val color: Int,
    private val background: Int,
    private val padding: Float,
    private val radius: Float,
    private val height: Int,
    private val middle: Int,
) : ReplacementSpan() {
    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        metrics: Paint.FontMetricsInt?,
    ): Int = (TextPaint(paint).apply { typeface = font }.measureText(text, start, end) + 2 * padding).roundToInt()

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val own = TextPaint(paint).apply { typeface = font }
        val width = own.measureText(text, start, end)
        val from = y + middle - height / 2f
        own.color = background
        canvas.drawRoundRect(x, from, x + width + 2 * padding, from + height, radius, radius, own)
        own.color = color
        canvas.drawText(text, start, end, x + padding, y.toFloat(), own)
    }
}

/** The colours 7TV draws a name in. Where the name stands is only known once the line is laid out. */
internal class NamePaintSpan(
    private val paint: NamePaint,
) : CharacterStyle(),
    UpdateAppearance {
    private var shader: Shader? = null

    override fun updateDrawState(paint: TextPaint) {
        paint.shader = shader
    }

    @Suppress("LongParameterList")
    fun place(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        val angle = Math.toRadians(paint.angle.toDouble())
        val x = sin(angle).toFloat()
        val y = -cos(angle).toFloat()
        val length = abs((right - left) * x) + abs((bottom - top) * y)
        val stops = paint.stops.sortedBy(PaintStop::at)
        val first = stops.first().at
        // Two at the same place can't be told apart from nothing at all.
        val reach = max(stops.last().at - first, 0.001f)
        val startX = (left + right) / 2 + x * length * (first - HALF)
        val startY = (top + bottom) / 2 + y * length * (first - HALF)
        shader =
            LinearGradient(
                startX,
                startY,
                startX + x * length * reach,
                startY + y * length * reach,
                stops.map(PaintStop::argb).toIntArray(),
                stops.map { (it.at - first) / reach }.toFloatArray(),
                if (paint.repeat) Shader.TileMode.REPEAT else Shader.TileMode.CLAMP,
            )
    }

    companion object {
        private const val HALF = 0.5f

        /** Null for those that aren't colours in a row: pictures, and circles. */
        fun of(paint: NamePaint?): NamePaintSpan? =
            paint?.takeIf { it.function == PaintFunction.LINEAR_GRADIENT && it.stops.size > 1 }?.let(::NamePaintSpan)
    }
}
