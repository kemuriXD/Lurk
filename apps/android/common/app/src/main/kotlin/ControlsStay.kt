package io.github.kemurixd.lurk.android.common.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import io.github.kemurixd.lurk.android.common.app.layout.AppLayout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val PHONE_CONTROLS_STAY = 3.seconds
private val TV_CONTROLS_STAY = 5.seconds

/** What TalkBack asks for on the systems that let it. */
private val SCREEN_READER_STAY = 10.seconds

/**
 * How long the player's controls stay after the last press. Reaching for a remote takes longer than for a screen, and
 * the system can ask for more: for a screen reader, or because the viewer has set it so. Before Android 10 it has no
 * such answer, so there only a screen reader counts.
 */
internal fun controlsStay(
    context: Context,
    layout: AppLayout,
): Duration {
    val usual =
        when (layout) {
            AppLayout.PHONE -> PHONE_CONTROLS_STAY
            AppLayout.TV -> TV_CONTROLS_STAY
        }
    val system = context.getSystemService(AccessibilityManager::class.java)
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
            system
                .getRecommendedTimeoutMillis(
                    usual.inWholeMilliseconds.toInt(),
                    AccessibilityManager.FLAG_CONTENT_CONTROLS,
                ).milliseconds
        }

        system.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN).isNotEmpty() -> {
            maxOf(usual, SCREEN_READER_STAY)
        }

        else -> {
            usual
        }
    }
}
