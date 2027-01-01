package io.github.kemurixd.lurk.android.phone

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.phone.browse.FilterSheet
import io.github.kemurixd.lurk.android.phone.browse.WatchInstead
import io.github.kemurixd.lurk.android.phone.watch.ChannelText
import io.github.kemurixd.lurk.android.phone.watch.watched
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The logos of the services: how high they are, the room between two, and their colours on dark and on light. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class LogosTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(
        light: Boolean = false,
        content: @Composable () -> Unit,
    ) = compose.setContent { LurkTheme(light, content) }

    private fun SemanticsNodeInteraction.logos(): Map<Color, Float> = captureToImage().logos(compose.density.density)

    @Test
    fun underTheVideo() {
        show { ChannelText(watched(Platform.TWITCH), live = true, gap = 5.dp) }
        assertLogos(mapOf(TwitchOnDark to 18f), compose.onRoot().logos())
    }

    @Test
    fun underTheVideoInTheLightTheme() {
        show(light = true) { ChannelText(watched(Platform.KICK), live = true, gap = 5.dp) }
        assertLogos(mapOf(KickOnLight to 18f), compose.onRoot().logos())
    }

    @Test
    fun inTheFilter() {
        show { FilterSheet(PlatformFilter.ALL, onSelect = {}, onDismiss = {}) }
        compose.waitForIdle()
        val both = compose.onNodeWithText("Twitch and Kick")
        assertLogos(mapOf(TwitchOnDark to 25f, KickOnDark to 25f), both.logos())
        val room = both.captureToImage().between(TwitchOnDark, KickOnDark, compose.density.density)
        assertTrue("$room", room in 6f..10f)
        assertLogos(mapOf(TwitchOnDark to 25f), compose.onNodeWithText("Twitch").logos())
        assertLogos(mapOf(KickOnDark to 25f), compose.onNodeWithText("Kick").logos())
    }

    /** The button is white while the page is dark, and the other way round. */
    @Test
    fun onTheWhiteButton() {
        show { WatchInstead(Platform.KICK) {} }
        assertEquals(setOf(KickOnLight), compose.onRoot().logos().keys)
    }

    @Test
    fun onTheDarkButtonOfTheLightTheme() {
        show(light = true) { WatchInstead(Platform.TWITCH) {} }
        assertEquals(setOf(TwitchOnDark), compose.onRoot().logos().keys)
    }
}
