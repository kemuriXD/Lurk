package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import org.junit.Assert.assertEquals
import org.junit.Test

class PictureClockTest {
    private class Ticks : ScreenTicks {
        var time = 0L
        var woken = 0
        private var due: Pair<Long, () -> Unit>? = null

        override fun now() = time

        override fun after(
            millis: Long,
            tick: () -> Unit,
        ) {
            due = time + millis to tick
        }

        override fun cancel() {
            due = null
        }

        fun runTo(end: Long) {
            while (true) {
                val (at, tick) = due?.takeIf { it.first <= end } ?: break
                due = null
                time = at
                woken++
                tick()
            }
            time = end
        }
    }

    private val ticks = Ticks()
    private val clock = PictureClock(ticks, leastMillis = 20).apply { isOn = true }

    /** Changes every [step]. */
    private class Every(
        private val step: Long,
    ) : Moving {
        val shown = ArrayList<Long>()

        override fun moveTo(now: Long): Long {
            shown += now
            return (now / step + 1) * step
        }
    }

    @Test
    fun `wakes once for all, when the first of them changes`() {
        val fast = Every(40)
        val slow = Every(100)
        clock.join(fast)
        clock.join(slow)

        ticks.runTo(100)

        assertEquals(listOf(0L, 40L, 80L, 100L), fast.shown)
        assertEquals(fast.shown, slow.shown)
        assertEquals(4, ticks.woken)
    }

    @Test
    fun `is never woken more often than it may`() {
        listOf(30L, 31L, 32L, 33L).forEach { clock.join(Every(it)) }

        ticks.runTo(1_000)

        assertEquals(true, ticks.woken <= 51)
    }

    @Test
    fun `sleeps while nothing moves`() {
        val one = Every(40)
        ticks.runTo(1_000)
        assertEquals(0, ticks.woken)

        clock.join(one)
        ticks.runTo(1_100)
        clock.leave(one)
        val woken = ticks.woken
        ticks.runTo(2_000)

        assertEquals(woken, ticks.woken)
    }

    @Test
    fun `stands still while held or off, and goes on after that`() {
        val one = Every(40)
        clock.join(one)
        ticks.runTo(100)

        clock.isHeld = true
        ticks.runTo(200)
        clock.isOn = false
        clock.isHeld = false
        ticks.runTo(300)
        assertEquals(listOf(0L, 40L, 80L), one.shown)

        clock.isOn = true
        ticks.runTo(330)
        assertEquals(listOf(0L, 40L, 80L, 300L, 320L), one.shown)
    }
}
