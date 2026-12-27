package io.github.kemurixd.lurk.android.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.kemurixd.lurk.android.common.app.layout.AppLayout
import io.github.kemurixd.lurk.android.phone.PhoneApp
import io.github.kemurixd.lurk.android.tv.TvApp
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * The app's only way in, for phones and TVs alike. "Open" after an install and the notification ask for the plain
 * launcher activity on a TV too, so one for each layout would show the phone's there.
 */
class MainActivity :
    ComponentActivity(),
    KoinComponent {
    private val layout: AppLayout by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        // The app's own opening starts on the same empty screen, so the system's is taken away at once, with no fade.
        installSplashScreen().setOnExitAnimationListener { it.remove() }
        super.onCreate(savedInstanceState)
        // Lurk starts dark whatever the device is on, so the bars' icons are light.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            when (layout) {
                AppLayout.PHONE -> PhoneApp()
                AppLayout.TV -> TvApp()
            }
        }
    }
}
