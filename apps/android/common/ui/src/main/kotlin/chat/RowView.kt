package io.github.kemurixd.lurk.android.common.ui.chat

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.ChatPictures
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.Moving
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureClock
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureKey
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureViewer
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.Sheet

/** One line of chat, drawn from what [RowSetter] made of it. */
internal class RowView(
    context: Context,
    private val pictures: ChatPictures,
    private val clock: PictureClock,
) : View(context),
    PictureViewer,
    Moving {
    private var row: SetRow? = null
    private var gap = 0
    private var sheets = emptyArray<Sheet?>()
    private var frames = IntArray(0)
    private var isShown = false

    private val shapes = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Pictures are drawn at the size they have. */
    private val exact = Paint()

    /** Where the line itself begins, below the room to the one above. */
    val lineTop: Int get() = top + gap

    fun show(
        row: SetRow,
        gap: Int,
    ) {
        if (row === this.row && gap == this.gap) return
        val wasShown = isShown
        rest()
        val resizes = row.height + gap != (this.row?.height ?: -1) + this.gap
        this.row = row
        this.gap = gap
        sheets = arrayOfNulls(row.pictures.size)
        frames = IntArray(row.pictures.size)
        if (wasShown) start()
        if (resizes) requestLayout()
        invalidate()
    }

    /** It is on screen now: gets its pictures, and moves them. */
    fun start() {
        if (isShown) return
        isShown = true
        val row = row ?: return
        row.pictures.forEachIndexed { index, picture -> sheets[index] = pictures.watch(picture.key, this) }
        joinIfMoving()
    }

    /** It isn't any more. The pictures go, so that the memory for them is free. */
    fun rest() {
        if (!isShown) return
        isShown = false
        clock.leave(this)
        row?.pictures?.forEach { pictures.leave(it.key, this) }
        sheets.fill(null)
    }

    private fun joinIfMoving() {
        if (sheets.none { it?.isMoving == true }) return
        val now = clock.now()
        sheets.forEachIndexed { index, sheet -> frames[index] = sheet?.frameAt(now) ?: 0 }
        clock.join(this)
    }

    override fun onPicture(
        key: PictureKey,
        sheet: Sheet,
    ) {
        row?.pictures?.forEachIndexed { index, picture -> if (picture.key == key) sheets[index] = sheet }
        joinIfMoving()
        invalidate()
    }

    override fun moveTo(now: Long): Long {
        var next = Long.MAX_VALUE
        var isOther = false
        for (index in sheets.indices) {
            val sheet = sheets[index]?.takeIf { it.isMoving } ?: continue
            val frame = sheet.frameAt(now)
            isOther = isOther || frame != frames[index]
            frames[index] = frame
            next = minOf(next, sheet.nextAfter(now))
        }
        if (isOther) invalidate()
        return next
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) = setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (row?.height ?: 0) + gap)

    override fun onDraw(canvas: Canvas) {
        val row = row ?: return
        canvas.translate(0f, gap.toFloat())
        row.drawBelow(canvas, shapes)
        for (index in sheets.indices) {
            sheets[index]?.let { row.drawPicture(canvas, index, it, frames[index], exact) }
        }
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.text = row?.description
    }
}
