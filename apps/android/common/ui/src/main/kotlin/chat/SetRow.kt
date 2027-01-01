package io.github.kemurixd.lurk.android.common.ui.chat

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.text.Layout
import android.text.Spanned
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureKey
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.Sheet

/** A line of chat laid out for one width: everything has its place, and only the pictures still have to come. */
internal class SetRow(
    val width: Int,
    val height: Int,
    private val card: Card?,
    private val texts: List<SetText>,
    private val icons: List<SetIcon>,
    val pictures: List<SetPicture>,
    /** For who has the screen read out. */
    val description: String,
    /** Some of its emotes are hidden until somebody taps it. */
    val isHiding: Boolean = false,
) {
    /** Where the links in it lead to, in reading order. */
    val links: List<String> = texts.flatMap { it.linksIn(0, it.layout.text.length) }

    class Card(
        val color: Int,
        val radius: Float,
    )

    class SetText(
        val layout: Layout,
        val x: Int,
        val y: Int,
    ) {
        fun linksIn(
            from: Int,
            to: Int,
        ): List<String> =
            (layout.text as? Spanned)
                ?.let { text -> text.getSpans(from, to, LinkSpan::class.java).sortedBy(text::getSpanStart) }
                .orEmpty()
                .map(LinkSpan::url)

        fun linkAt(
            atX: Float,
            atY: Float,
        ): String? {
            val line = layout.getLineForVertical(atY.toInt())
            val isOnLine = atY >= 0 && atY < layout.height && atX in layout.getLineLeft(line)..layout.getLineRight(line)
            if (!isOnLine) return null
            val at = layout.getOffsetForHorizontal(line, atX)
            return linksIn(at, at).firstOrNull()
        }
    }

    /** [drawable] is shared by all rows that have it. */
    class SetIcon(
        val drawable: Drawable,
        val place: Rect,
    )

    class SetPicture(
        val key: PictureKey,
        val place: Rect,
        val flipsX: Boolean = false,
        val flipsY: Boolean = false,
    )

    fun linkAt(
        x: Float,
        y: Float,
    ): String? = texts.firstNotNullOfOrNull { it.linkAt(x - it.x, y - it.y) }

    fun drawBelow(
        canvas: Canvas,
        paint: Paint,
    ) {
        card?.let {
            paint.color = it.color
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), it.radius, it.radius, paint)
        }
        icons.forEach {
            it.drawable.bounds = it.place
            it.drawable.draw(canvas)
        }
        texts.forEach {
            canvas.translate(it.x.toFloat(), it.y.toFloat())
            it.layout.draw(canvas)
            canvas.translate(-it.x.toFloat(), -it.y.toFloat())
        }
    }

    fun drawPicture(
        canvas: Canvas,
        number: Int,
        sheet: Sheet,
        frame: Int,
        paint: Paint,
    ) {
        val picture = pictures[number]
        val isFlipped = picture.flipsX || picture.flipsY
        if (isFlipped) {
            canvas.save()
            canvas.scale(
                if (picture.flipsX) -1f else 1f,
                if (picture.flipsY) -1f else 1f,
                picture.place.exactCenterX(),
                picture.place.exactCenterY(),
            )
        }
        sheet.draw(canvas, frame, picture.place, paint)
        if (isFlipped) canvas.restore()
    }
}
