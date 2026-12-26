package io.github.kemurixd.lurk.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.seconds

class LiveTargetTest {
    private val segment = 2.seconds
    private val base = LowLatencyPolicy.tuning(lowLatencyOn = true, capable = true, segment = segment)

    @Test
    fun balancedEqualsBase() {
        val t = liveTarget(base, BufferProfile.BALANCED, extraSegments = 0, segment = segment)
        assertEquals(5.seconds, t.targetOffset)
        assertEquals(base, t)
    }

    @Test
    fun stableAddsTwoSegments() {
        val t = liveTarget(base, BufferProfile.STABLE, extraSegments = 0, segment = segment)
        assertEquals(9.seconds, t.targetOffset)
        assertEquals(base.minOffset, t.minOffset)
        assertEquals(base.maxOffset, t.maxOffset)
        assertEquals(base.minSpeed, t.minSpeed)
        assertEquals(base.maxSpeed, t.maxSpeed)
    }

    @Test
    fun backoffAddsSegments() {
        val t = liveTarget(base, BufferProfile.BALANCED, extraSegments = 1, segment = segment)
        assertEquals(7.seconds, t.targetOffset)
    }

    @Test
    fun lowLatencyNeverBelowMin() {
        val t = liveTarget(base, BufferProfile.LOW_LATENCY, extraSegments = 0, segment = segment)
        assertEquals(4.seconds, t.targetOffset)
    }

    @Test
    fun backoffClampsAtMax() {
        val t = liveTarget(base, BufferProfile.BALANCED, extraSegments = 10, segment = segment)
        assertEquals(11.seconds, t.targetOffset)
    }

    @Test
    fun nullBasePassesThrough() {
        val off = LowLatencyPolicy.tuning(lowLatencyOn = false, capable = true, segment = segment)
        assertSame(off, liveTarget(off, BufferProfile.STABLE, extraSegments = 3, segment = segment))
    }

    @Test
    fun missingSegmentPassesThrough() {
        assertSame(base, liveTarget(base, BufferProfile.STABLE, extraSegments = 3, segment = null))
    }

    @Test
    fun balancedUsesMedia3Defaults() {
        val p = BufferProfile.BALANCED
        assertEquals(50.seconds, p.minBuffer)
        assertEquals(50.seconds, p.maxBuffer)
        assertEquals(1.seconds, p.playbackBuffer)
        assertEquals(2.seconds, p.rebufferBuffer)
    }

    @Test
    fun stableDoublesAndLowLatencyHalvesTheBuffer() {
        assertEquals(100.seconds, BufferProfile.STABLE.minBuffer)
        assertEquals(100.seconds, BufferProfile.STABLE.maxBuffer)
        assertEquals(25.seconds, BufferProfile.LOW_LATENCY.minBuffer)
        assertEquals(25.seconds, BufferProfile.LOW_LATENCY.maxBuffer)
        BufferProfile.entries.forEach {
            assertEquals(1.seconds, it.playbackBuffer)
            assertEquals(2.seconds, it.rebufferBuffer)
        }
    }

    @Test
    fun offsetsMatchTheProfiles() {
        assertEquals(2, BufferProfile.STABLE.offsetSegments)
        assertEquals(0, BufferProfile.BALANCED.offsetSegments)
        assertEquals(-1, BufferProfile.LOW_LATENCY.offsetSegments)
    }
}
