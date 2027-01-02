package io.github.kemurixd.lurk.android.common.ui.chat

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import io.github.kemurixd.lurk.feature.chat.ChatRow

/** One line of chat by itself: what is held, or what somebody wrote. */
@Composable
fun ChatLine(
    row: ChatRow,
    lines: ChatLines,
    modifier: Modifier = Modifier,
    onTap: (ChatTap) -> Unit = {},
) {
    val tapped by rememberUpdatedState(onTap)
    AndroidView(
        factory = { LineView(it, lines) { tap -> tapped(tap) } },
        modifier = modifier,
        onReset = {},
        update = { it.show(row, lines) },
    )
}

/** Lays its line out at the width it is given. */
@SuppressLint("ViewConstructor")
private class LineView(
    context: Context,
    private var lines: ChatLines,
    private val onTap: (ChatTap) -> Unit,
) : ViewGroup(context) {
    private var row: ChatRow? = null
    private var line: RowView? = null

    fun show(
        row: ChatRow,
        lines: ChatLines,
    ) {
        if (lines !== this.lines || line == null) {
            removeAllViews()
            this.lines = lines
            line = RowView(context, lines.pictures, lines.clock, canBeTapped = true).also { it.onTap = ::tapped }
            addView(line)
        } else if (row === this.row) {
            return
        }
        this.row = row
        requestLayout()
    }

    private fun tapped(tap: RowTap) {
        val row = row ?: return
        val asked = tap.on(row)
        if (asked != null) return onTap(asked)
        lines.reveal(row)
        requestLayout()
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val row = row
        val line = line
        if (row == null || line == null) return setMeasuredDimension(width, 0)
        line.show(lines.of(row, width), gap = 0)
        line.measure(widthMeasureSpec, heightMeasureSpec)
        setMeasuredDimension(width, line.measuredHeight)
    }

    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) {
        line?.layout(0, 0, r - l, b - t)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        line?.start()
    }

    override fun onDetachedFromWindow() {
        line?.rest()
        super.onDetachedFromWindow()
    }
}
