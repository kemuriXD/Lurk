package io.github.kemurixd.lurk.android.phone.watch

import android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
import android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
import android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
import org.junit.Assert.assertEquals
import org.junit.Test

class TurningTest {
    @Test
    fun thePhonesListsStayUpright() {
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, orientationFor(watching = false, asked = null, isPhone = true))
    }

    @Test
    fun aStreamTurnsWithThePhone() {
        assertEquals(SCREEN_ORIENTATION_UNSPECIFIED, orientationFor(watching = true, asked = null, isPhone = true))
    }

    @Test
    fun theButtonTurnsItEitherWay() {
        assertEquals(
            SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            orientationFor(watching = true, asked = Way.SIDEWAYS, isPhone = true),
        )
        assertEquals(SCREEN_ORIENTATION_PORTRAIT, orientationFor(watching = true, asked = Way.UPRIGHT, isPhone = true))
    }

    @Test
    fun aTabletsListsTurnAsTheyLike() {
        assertEquals(SCREEN_ORIENTATION_UNSPECIFIED, orientationFor(watching = false, asked = null, isPhone = false))
    }

    @Test
    fun howThePhoneIsHeld() {
        listOf(0, 20, 340, 180, 359).forEach { assertEquals("$it", Way.UPRIGHT, heldAt(it)) }
        listOf(90, 270, 70, 290).forEach { assertEquals("$it", Way.SIDEWAYS, heldAt(it)) }
        listOf(45, 135, 225, 315, -1).forEach { assertEquals("$it", null, heldAt(it)) }
    }
}
