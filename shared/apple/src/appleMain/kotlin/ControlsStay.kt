package io.github.kemurixd.lurk.apple

import platform.UIKit.UIAccessibilityIsSwitchControlRunning
import platform.UIKit.UIAccessibilityIsVoiceOverRunning
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val PHONE_CONTROLS_STAY = 3.seconds
private val TV_CONTROLS_STAY = 5.seconds

/** UIKit has no recommended time to ask for, so this is what Android's screen reader users get. */
private val STEPPED_THROUGH_STAY = 10.seconds

/** How long the player's controls stay after the last press. Reaching for a remote takes longer than for a screen. */
internal fun controlsStay(
    tv: Boolean,
    steppedThrough: Boolean,
): Duration =
    when {
        steppedThrough -> STEPPED_THROUGH_STAY
        tv -> TV_CONTROLS_STAY
        else -> PHONE_CONTROLS_STAY
    }

/** Whether VoiceOver or Switch Control moves from one button to the next. Ask on the main thread. */
internal fun buttonsAreSteppedThrough(): Boolean =
    UIAccessibilityIsVoiceOverRunning() || UIAccessibilityIsSwitchControlRunning()
