package io.github.kemurixd.lurk.apple

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** Whoever moves from button to button with VoiceOver or Switch Control needs longer to reach one. */
class ControlsStayTest {
    @Test
    fun controlsStayLongerOnTv() {
        assertEquals(3.seconds, controlsStay(tv = false, steppedThrough = false))
        assertEquals(5.seconds, controlsStay(tv = true, steppedThrough = false))
    }

    @Test
    fun controlsSteppedThroughStayAsLongAsOnAndroid() {
        assertEquals(10.seconds, controlsStay(tv = false, steppedThrough = true))
        assertEquals(10.seconds, controlsStay(tv = true, steppedThrough = true))
    }
}
