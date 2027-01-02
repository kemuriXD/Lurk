package io.github.kemurixd.lurk.android.common.ui.chat

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.ChatPictures
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.Moving
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureClock
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureKey
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureViewer
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.Sheet
import io.github.kemurixd.lurk.feature.chat.ChatPiece

private const val NOWHERE = Float.NEGATIVE_INFINITY

internal sealed interface RowTap {
    data class Link(
        val url: String,
    ) : RowTap

    data class Emote(
        val emote: ChatPiece.Emote,
    ) : RowTap

    /** The name of who wrote it. */
    data object Name : RowTap

    data object Held : RowTap

    /** Somebody wants to see what is hidden in it. */
    data object Reveal : RowTap
}

/**
 * One line of chat, drawn from what [RowSetter] made of it. Most of its functions are the system's, hence the
 * suppression.
 */
@Suppress("TooManyFunctions")
internal class RowView(
    context: Context,
    private val pictures: ChatPictures,
    private val clock: PictureClock,
    private val canBeTapped: Boolean = false,
) : View(context),
    PictureViewer,
    Moving,
    Waiting {
    private var row: SetRow? = null
    private var gap = 0
    private var sheets = emptyArray<Sheet?>()
    private var frames = IntArray(0)
    private var isShown = false

    private val shapes = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Pictures are drawn at the size they have. */
    private val exact = Paint()

    private var touchX = 0f
    private var touchY = NOWHERE

    /** Told what was tapped. */
    var onTap: (RowTap) -> Unit = {}

    /** Where the line itself begins, below the room to the one above. */
    val lineTop: Int get() = top + gap

    /** Some of it is hidden until it is tapped. */
    val isHiding: Boolean get() = row?.isHiding == true

    override val waitsFor: String?
        get() = row?.pictures?.find { isShown && pictures.isComing(it.key) }?.let { "the picture ${it.key.url}" }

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
        isClickable = canBeTapped && row.canBeOpened
        isLongClickable = canBeTapped && row.canBeHeld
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
        if (isOther) (parent as? ChatListView)?.redraw(this) ?: invalidate()
        return next
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) = setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (row?.height ?: 0) + gap)

    /** Whether the system has kept what this draws now. */
    internal var isRecorded = false

    override fun onDraw(canvas: Canvas) {
        isRecorded = canvas !== (parent as? ChatListView)?.standIn
        val row = row ?: return
        canvas.translate(0f, gap.toFloat())
        row.drawBelow(canvas, shapes)
        for (index in sheets.indices) {
            sheets[index]?.let { row.drawPicture(canvas, index, it, frames[index], exact) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        touchX = event.x
        touchY = event.y - gap
        return super.onTouchEvent(event)
    }

    /** A screen reader doesn't say where: then it is the first thing there is to open. */
    override fun performAccessibilityAction(
        action: Int,
        arguments: Bundle?,
    ): Boolean {
        touchY = NOWHERE
        return super.performAccessibilityAction(action, arguments)
    }

    override fun performClick(): Boolean {
        super.performClick()
        val row = row ?: return false
        val isTouched = touchY != NOWHERE
        (if (isTouched) row.tapAt(touchX, touchY) else row.firstTap)?.let(onTap)
        return true
    }

    override fun performLongClick(): Boolean {
        if (!isLongClickable) return super.performLongClick()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onTap(RowTap.Held)
        return true
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.text = row?.description
    }
}
