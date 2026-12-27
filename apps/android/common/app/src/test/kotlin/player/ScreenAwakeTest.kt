package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ScreenAwakeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theScreenStaysOnOnlyWhilePlaying() {
        var watching by mutableStateOf(true)
        var playing by mutableStateOf(false)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            if (watching) rememberScreenAwake(playing)
        }
        compose.runOnIdle { assertFalse(view.keepScreenOn, "before it plays") }

        playing = true
        compose.runOnIdle { assertTrue(view.keepScreenOn, "while it plays") }

        playing = false
        compose.runOnIdle { assertFalse(view.keepScreenOn, "paused") }

        playing = true
        compose.waitForIdle()
        watching = false
        compose.runOnIdle { assertFalse(view.keepScreenOn, "after leaving the screen") }
    }
}
