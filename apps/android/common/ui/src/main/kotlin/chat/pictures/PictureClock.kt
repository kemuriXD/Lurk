package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.Choreographer

/** Something on screen with moving pictures in it. */
internal fun interface Moving {
    /** Shows what is to be seen at [now], and returns when that changes next. */
    fun moveTo(now: Long): Long
}

/** Calls back with the next picture of the screen that comes after a while. */
internal interface ScreenTicks {
    fun now(): Long

    fun after(
        millis: Long,
        tick: () -> Unit,
    )

    fun cancel()
}

/**
 * Moves all pictures in a chat. The app is woken once for all that change, and not at all while nothing moves: when
 * none is on screen, while the list flies by, and while chat can't be seen. For the main thread only.
 */
internal class PictureClock(
    private val ticks: ScreenTicks,
    /** The app isn't woken more often than this, however many pictures there are. */
    private val leastMillis: Int,
) {
    private val moving = LinkedHashSet<Moving>()
    private var isTicking = false

    /** Chat is on screen. */
    var isOn = false
        set(value) {
            field = value
            tick()
        }

    /** The list moves so fast that nobody could make anything out. */
    var isHeld = false
        set(value) {
            if (field == value) return
            field = value
            tick()
        }

    /** Returns the time that is shown, so that what joins is in step with the others. */
    fun now(): Long = ticks.now()

    fun join(one: Moving) {
        if (moving.add(one)) tick()
    }

    fun leave(one: Moving) {
        moving -= one
        if (moving.isEmpty()) stop()
    }

    private fun stop() {
        ticks.cancel()
        isTicking = false
    }

    private fun tick() {
        when {
            !isOn || isHeld || moving.isEmpty() -> {
                stop()
            }

            !isTicking -> {
                isTicking = true
                ticks.after(0, ::move)
            }
        }
    }

    private fun move() {
        isTicking = false
        if (!isOn || isHeld || moving.isEmpty()) return
        val now = ticks.now()
        var next = Long.MAX_VALUE
        moving.forEach { next = minOf(next, it.moveTo(now)) }
        isTicking = true
        ticks.after(maxOf(next - now, leastMillis.toLong()), ::move)
    }
}

internal class ChoreographerTicks : ScreenTicks {
    private var tick: (() -> Unit)? = null
    private val callback = Choreographer.FrameCallback { tick?.invoke() }

    override fun now(): Long = SystemClock.uptimeMillis()

    override fun after(
        millis: Long,
        tick: () -> Unit,
    ) {
        this.tick = tick
        Choreographer.getInstance().postFrameCallbackDelayed(callback, millis)
    }

    override fun cancel() = Choreographer.getInstance().removeFrameCallback(callback)
}

/** False when the system is set to do without animations. */
internal fun isMotionAllowed(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
