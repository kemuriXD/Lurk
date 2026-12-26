package io.github.kemurixd.lurk.feature.common

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class VisitTest {
    private val justUnder = (29.minutes + 59.seconds).inWholeMilliseconds
    private val limit = 30.minutes.inWholeMilliseconds

    @Test
    fun aShortAbsenceStays() {
        assertFalse(startsFresh(0, playing = false))
        assertFalse(startsFresh(justUnder, playing = false))
        assertFalse(startsFresh(limit - 1, playing = false))
    }

    @Test
    fun thirtyMinutesOrMoreStartsFresh() {
        assertTrue(startsFresh(limit, playing = false))
        assertTrue(startsFresh(24.hours.inWholeMilliseconds, playing = false))
    }

    @Test
    fun aPlayingStreamStays() {
        assertFalse(startsFresh(limit, playing = true))
        assertFalse(startsFresh(24.hours.inWholeMilliseconds, playing = true))
    }

    @Test
    fun aClockSetBackStays() {
        assertFalse(startsFresh(-1, playing = false))
        assertFalse(startsFresh(-limit, playing = false))
    }
}
