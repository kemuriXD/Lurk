package io.github.kemurixd.lurk.android.tv

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.tv.watch.TvWatchChannel
import io.github.kemurixd.lurk.android.tv.watch.watched
import io.github.kemurixd.lurk.core.model.Platform
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The logos of the services on a TV: how high they are, and their colours with the focus and without. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class LogosTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(content: @Composable () -> Unit) = compose.setContent { LurkTheme(content = content) }

    private fun logos(): Map<Color, Float> = compose.onRoot().captureToImage().logos(compose.density.density)

    @Test
    fun aButtonForBothHasOneBesideTheOther() {
        show { TvPill("Sign in with your phone", focused = false, marks = Platform.entries) }
        assertLogos(mapOf(TwitchOnDark to 22f, KickOnDark to 22f), logos())
    }

    @Test
    fun theyAreDarkerOnTheWhiteOfTheFocus() {
        var focused by mutableStateOf(false)
        var marks by mutableStateOf(listOf(Platform.KICK))
        show { TvPill("Watch instead", focused, marks = marks) }
        assertEquals(setOf(KickOnDark), logos().keys)

        focused = true
        compose.waitForIdle()
        assertEquals(setOf(KickOnLight), logos().keys)

        marks = Platform.entries
        compose.waitForIdle()
        assertEquals(setOf(TwitchOnLight, KickOnLight), logos().keys)
    }

    @Test
    fun whileWatching() {
        show { TvWatchChannel(watched(Platform.TWITCH)) }
        assertLogos(mapOf(TwitchOnDark to 18f), logos())
    }
}
