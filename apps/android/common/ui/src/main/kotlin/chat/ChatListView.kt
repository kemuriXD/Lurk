package io.github.kemurixd.lurk.android.common.ui.chat

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.os.Trace
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.ChatPictures
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.ChoreographerTicks
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureClock
import io.github.kemurixd.lurk.android.common.ui.isSlowDevice
import io.github.kemurixd.lurk.feature.chat.ChatRow
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** More than fit on any screen. Older ones are laid out once somebody scrolls up to them. */
private const val LAID_OUT_AHEAD = 40
private const val LAID_OUT_KEPT = 200
private const val MOST_SPARE_VIEWS = 20
private const val LEAST_MILLIS = 16
private const val LEAST_MILLIS_SLOW = 40

/** Nobody can make out a picture that moves on by this much from one picture of the screen to the next, in dp. */
private const val FAST = 16

/**
 * The lines of chat, the newest at the bottom. It stays at the end by itself until somebody scrolls up. From then on
 * the line at the top stays where it is, whatever comes, goes or changes.
 *
 * New lines are laid out on [setting], away from the main thread, and then all shown at once.
 *
 * Most of its functions are the system's, hence the suppression.
 */
@Suppress("TooManyFunctions")
@SuppressLint("ViewConstructor")
internal class ChatListView(
    context: Context,
    private val pictures: ChatPictures = ChatPictures.of(context),
    private val clock: PictureClock =
        PictureClock(ChoreographerTicks(), if (isSlowDevice(context)) LEAST_MILLIS_SLOW else LEAST_MILLIS),
    private val setting: CoroutineDispatcher = Dispatchers.Default,
    private val loadEmoji: (RowSetter) -> Unit = { it.loadEmoji() },
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val canBeTapped: Boolean = false,
) : RecyclerView(context),
    Waiting {
    private class Asked(
        val rows: List<ChatRow>,
        val style: ChatStyle,
        val width: Int,
    )

    private class Lines(
        val setter: RowSetter,
    ) {
        private val done = LruCache<String, Pair<ChatRow, SetRow>>(LAID_OUT_KEPT)

        fun of(row: ChatRow): SetRow {
            done[row.id]?.let { (of, line) -> if (of === row) return line }
            return setter.set(row).also { done.put(row.id, row to it) }
        }

        fun reveal(row: ChatRow) {
            setter.reveal(row.id)
            done.remove(row.id)
        }
    }

    private val rows = Rows()
    private val lines = LinearLayoutManager(context).apply { stackFromEnd = true }
    private val asked = MutableStateFlow<Asked?>(null)
    private var done: Asked? = null

    /** A finger rests on it. New lines wait then, or the one under it would be gone before it is held. */
    private val isUnderFinger = MutableStateFlow(false)
    private var scope: CoroutineScope? = null
    private val fast = FAST * resources.displayMetrics.density

    /** Told whether the list stays at the end, and how many lines have come since it doesn't. */
    var onPlace: (atEnd: Boolean, unseen: Int) -> Unit = { _, _ -> }

    /** Told what was tapped or held. */
    var onTap: (ChatTap) -> Unit = {}

    /** Leaves out the line at the top while it isn't all there, for lists that nobody scrolls. */
    var showsWholeLinesOnly = false

    var isAtEnd = true
        private set
    private var unseen = 0

    init {
        adapter = rows
        layoutManager = lines
        itemAnimator = null
        overScrollMode = OVER_SCROLL_NEVER
        setHasFixedSize(true)
        recycledViewPool.setMaxRecycledViews(0, MOST_SPARE_VIEWS)
    }

    fun show(
        rows: List<ChatRow>,
        style: ChatStyle,
    ) {
        val last = asked.value
        if (last?.rows !== rows || last.style != style) asked.value = Asked(rows, style, innerWidth)
    }

    override val waitsFor: String?
        get() {
            val asked = asked.value?.takeIf { isAttachedToWindow && it.width > 0 && height > 0 } ?: return null
            val isBehind = asked !== done || hasPendingAdapterUpdates() || (childCount == 0 && asked.rows.isNotEmpty())
            return if (isBehind) "${asked.rows.size} lines" else null
        }

    private val innerWidth: Int get() = width - paddingLeft - paddingRight

    fun goToEnd() {
        stopScroll()
        place(atEnd = true, unseen = 0)
        if (rows.itemCount > 0) scrollToPosition(rows.itemCount - 1)
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw) asked.value = asked.value?.let { Asked(it.rows, it.style, innerWidth) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope =
            CoroutineScope(main).also {
                it.launch {
                    asked.filterNotNull().collect {
                        isUnderFinger.first { isIt -> !isIt }
                        asked.value?.let { newest -> if (newest.width > 0) layOut(newest) }
                    }
                }
            }
    }

    override fun onDetachedFromWindow() {
        scope?.cancel()
        scope = null
        isUnderFinger.value = false
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        clock.isOn = isVisible
    }

    private suspend fun layOut(asked: Asked) {
        val before = rows.lines?.takeIf { it.setter.style == asked.style && it.setter.width == asked.width }
        val shown = rows.shown
        val (lines, changes) =
            withContext(setting) {
                layingOut {
                    val lines = before ?: Lines(RowSetter(context, asked.style, asked.width).also(loadEmoji))
                    asked.rows.takeLast(LAID_OUT_AHEAD).forEach(lines::of)
                    lines to changesBetween(shown, asked.rows)
                }
            }
        Trace.beginSection("Chat lines")
        change(asked.rows, lines, changes, isOtherLook = before == null)
        done = asked
        Trace.endSection()
    }

    private fun change(
        now: List<ChatRow>,
        lines: Lines,
        changes: List<RowChange>?,
        isOtherLook: Boolean,
    ) {
        if (!isOtherLook && changes?.isEmpty() == true) {
            rows.shown = now
            return
        }
        val kept = if (isAtEnd) null else lineAtTop(now)
        rows.shown = now
        rows.lines = lines
        if (changes == null) {
            rows.notifyDataSetChanged()
        } else {
            changes.forEach(rows::tell)
            if (isOtherLook) rows.notifyItemRangeChanged(0, now.size, Unit)
        }
        when {
            now.isEmpty() -> {
                place(atEnd = true, unseen = 0)
            }

            isAtEnd -> {
                scrollToPosition(now.lastIndex)
            }

            else -> {
                kept?.let { (at, top) -> this.lines.scrollToPositionWithOffset(at, top) }
                val added = changes.orEmpty().filterIsInstance<RowChange.Added>().sumOf { it.count }
                place(atEnd = false, unseen = minOf(unseen + added, now.size))
            }
        }
    }

    /** The first line that is all on screen and still there in [now]: where it is then, and how far from the top. */
    private fun lineAtTop(now: List<ChatRow>): Pair<Int, Int>? {
        val at = HashMap<String, Int>(now.size * 2)
        now.forEachIndexed { index, row -> at[row.id] = index }
        return (0 until childCount)
            .map(::getChildAt)
            .filter { it.top + rows.gap >= paddingTop }
            .firstNotNullOfOrNull { child ->
                val position = getChildAdapterPosition(child)
                rows.shown
                    .getOrNull(position)
                    ?.let { at[it.id] }
                    ?.let { it to child.top - paddingTop }
            }
    }

    private fun place(
        atEnd: Boolean,
        unseen: Int,
    ) {
        if (atEnd == isAtEnd && unseen == this.unseen) return
        isAtEnd = atEnd
        this.unseen = unseen
        onPlace(atEnd, unseen)
    }

    override fun onScrolled(
        dx: Int,
        dy: Int,
    ) {
        if (dy == 0) return
        clock.isHeld = scrollState != SCROLL_STATE_IDLE && dy !in -fast.toInt()..fast.toInt()
        if (!canScrollVertically(1)) {
            place(atEnd = true, unseen = 0)
        } else if (dy < 0) {
            place(atEnd = false, unseen = unseen)
        }
    }

    override fun onScrollStateChanged(state: Int) {
        if (state == SCROLL_STATE_IDLE) clock.isHeld = false else isUnderFinger.value = false
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) isUnderFinger.value = canBeTapped
        return super.dispatchTouchEvent(event).also {
            val isGone = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
            if (isGone) isUnderFinger.value = false
        }
    }

    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) {
        super.onLayout(changed, l, t, r, b)
        if (!showsWholeLinesOnly) return
        for (index in 0 until childCount) {
            val child = getChildAt(index) as RowView
            child.visibility = if (child.lineTop < paddingTop) View.INVISIBLE else View.VISIBLE
        }
    }

    private var isRedrawing = false

    /** Passes for the screen while a line records what it draws. Null where a line can't be drawn by itself. */
    internal var standIn: Canvas? = StandIn.takeIf { Build.VERSION.SDK_INT < Build.VERSION_CODES.Q }

    /**
     * Draws only [row] again, for its moving pictures. Before Android 10 nothing around it may hear of that: Compose
     * would record its layer anew, and there that costs a second picture of the screen each time.
     */
    fun redraw(row: RowView) {
        val window = rootView.parent
        val canvas = standIn
        val isAlone = canvas != null && window != null && isHardwareAccelerated
        // One that is left out isn't drawn, so there is nothing to record.
        if (!isAlone || row.visibility != VISIBLE) return row.invalidate()
        isRedrawing = true
        row.isRecorded = false
        row.invalidate()
        // It fails once the line is recorded, as the stand-in can't show it. Compose records its own layers this way.
        runCatching { drawChild(canvas, row, drawingTime) }
        isRedrawing = false
        if (row.isRecorded) {
            window.onDescendantInvalidated(rootView, row)
        } else {
            row.invalidate()
            // The line may count as invalid already, and then it tells nobody.
            super.onDescendantInvalidated(row, row)
        }
    }

    override fun onDescendantInvalidated(
        child: View,
        target: View,
    ) {
        if (!isRedrawing) super.onDescendantInvalidated(child, target)
    }

    private object StandIn : Canvas() {
        override fun isHardwareAccelerated(): Boolean = true

        @Deprecated("The versions this is for ask it")
        override fun quickReject(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            type: EdgeType,
        ): Boolean = false
    }

    private class Holder(
        val view: RowView,
    ) : ViewHolder(view)

    private inner class Rows : Adapter<Holder>() {
        var shown: List<ChatRow> = emptyList()
        var lines: Lines? = null

        val gap: Int get() = lines?.setter?.style?.let { (it.gap * it.scale).toInt() } ?: 0

        fun tell(change: RowChange) =
            when (change) {
                is RowChange.Added -> notifyItemRangeInserted(change.at, change.count)
                is RowChange.Removed -> notifyItemRangeRemoved(change.at, change.count)
                is RowChange.Changed -> notifyItemRangeChanged(change.at, change.count, Unit)
            }

        override fun getItemCount(): Int = shown.size

        override fun onCreateViewHolder(
            parent: ViewGroup,
            viewType: Int,
        ): Holder {
            val view = RowView(parent.context, pictures, clock, canBeTapped)
            view.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            return Holder(view).also { holder -> view.onTap = { onTap(holder.bindingAdapterPosition, it) } }
        }

        private fun onTap(
            position: Int,
            tap: RowTap,
        ) {
            val row = shown.getOrNull(position) ?: return
            val asked = tap.on(row)
            if (asked != null) {
                this@ChatListView.onTap(asked)
            } else {
                lines?.reveal(row)
                notifyItemChanged(position, Unit)
            }
        }

        override fun onBindViewHolder(
            holder: Holder,
            position: Int,
        ) {
            lines?.let { holder.view.show(it.of(shown[position]), gap) }
        }

        override fun onViewAttachedToWindow(holder: Holder) = holder.view.start()

        override fun onViewDetachedFromWindow(holder: Holder) = holder.view.rest()
    }
}
