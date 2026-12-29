package io.github.kemurixd.lurk.apple

import platform.UIKit.UIAccessibilityIsSwitchControlRunning
import platform.UIKit.UIAccessibilityIsVoiceOverRunning
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val PHONE_CONTROLS_STAY = 3.seconds
private val TV_CONTROLS_STAY = 5.seconds

/**
 * How long the player's controls stay after the last press. Reaching for a remote takes longer than for a screen.
 *
 * [steppedThrough] has no limit: a step from one button to the next is no press, so the controls would go while
 * they are still being read. The viewer hides them.
 */
internal fun controlsStay(
    tv: Boolean,
    steppedThrough: Boolean,
): Duration =
    when {
        steppedThrough -> Duration.INFINITE
        tv -> TV_CONTROLS_STAY
        else -> PHONE_CONTROLS_STAY
    }

/** Whether VoiceOver or Switch Control moves from one button to the next. Ask on the main thread. */
internal fun buttonsAreSteppedThrough(): Boolean =
    UIAccessibilityIsVoiceOverRunning() || UIAccessibilityIsSwitchControlRunning()
