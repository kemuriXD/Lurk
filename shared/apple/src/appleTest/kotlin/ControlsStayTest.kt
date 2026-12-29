package io.github.kemurixd.lurk.apple

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Whoever moves from button to button with VoiceOver or Switch Control must not lose them on the way. */
class ControlsStayTest {
    @Test
    fun controlsStayLongerOnTv() {
        assertEquals(3.seconds, controlsStay(tv = false, steppedThrough = false))
        assertEquals(5.seconds, controlsStay(tv = true, steppedThrough = false))
    }

    @Test
    fun controlsSteppedThroughStayUntilTheyAreHidden() {
        assertEquals(Duration.INFINITE, controlsStay(tv = false, steppedThrough = true))
        assertEquals(Duration.INFINITE, controlsStay(tv = true, steppedThrough = true))
    }
}
