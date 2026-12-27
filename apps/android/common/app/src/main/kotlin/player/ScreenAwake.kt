package io.github.kemurixd.lurk.android.common.app.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView

/**
 * Keeps the screen on while [playing]: nobody touches a remote or a phone during a stream. Paused, or once the caller
 * leaves the screen, the device may sleep as usual. Used in one place per window.
 */
@Suppress("ComposableNaming") // Reads as what it does; it draws nothing.
@Composable
fun rememberScreenAwake(playing: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, playing) {
        view.keepScreenOn = playing
        onDispose { view.keepScreenOn = false }
    }
}
