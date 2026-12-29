package io.github.kemurixd.lurk.android.phone

import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/**
 * Asks for the fastest rate of the display for as long as it is shown. Some phones leave theirs a moment after an app
 * has opened, and the picture stands still for some frames while they change. The rates that views ask for by
 * themselves count for nothing there.
 */
@Composable
internal fun FastestFrames() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        window.askForRate(window.fastestRate())
        onDispose { window.askForRate(0f) }
    }
}

/** Without a change of resolution, or 0 when it isn't known. */
private fun Window.fastestRate(): Float {
    val display = decorView.display ?: return 0f
    val now = display.mode
    return display.supportedModes
        .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
        .maxOfOrNull { it.refreshRate } ?: 0f
}

private fun Window.askForRate(rate: Float) {
    attributes = attributes.apply { preferredRefreshRate = rate }
}
