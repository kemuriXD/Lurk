package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.testing.testStream
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val NEXT_TO_A_NAME = 18f

/** A service's logo stands alone in its colour, which depends on what it stands on. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class PlatformLogoTest {
    @get:Rule
    val compose = createComposeRule()

    /** The colours of all logos that can be seen, each with how high it is drawn. */
    private fun logos(content: @Composable () -> Unit): Map<Color, Float> {
        compose.setContent(content)
        return compose.onRoot().captureToImage().logos(compose.density.density)
    }

    private fun inARow(
        platform: Platform,
        light: Boolean,
    ) = logos {
        LurkTheme(light = light) { StreamRow(testStream(platform), onClick = {}, Modifier.width(372.dp)) }
    }

    private fun onACard(platform: Platform) =
        logos { LurkTheme { TvCard(testStream(platform), { false }, now = { 0 }) } }

    @Test
    fun twitchInARow() = assertLogos(mapOf(TwitchOnDark to NEXT_TO_A_NAME), inARow(Platform.TWITCH, light = false))

    @Test
    fun kickInARow() = assertLogos(mapOf(KickOnDark to NEXT_TO_A_NAME), inARow(Platform.KICK, light = false))

    @Test
    fun twitchInALightRow() = assertLogos(mapOf(TwitchOnLight to NEXT_TO_A_NAME), inARow(Platform.TWITCH, light = true))

    @Test
    fun kickInALightRow() = assertLogos(mapOf(KickOnLight to NEXT_TO_A_NAME), inARow(Platform.KICK, light = true))

    @Test
    fun twitchOnATvCard() = assertLogos(mapOf(TwitchOnDark to NEXT_TO_A_NAME), onACard(Platform.TWITCH))

    @Test
    fun kickOnATvCard() = assertLogos(mapOf(KickOnDark to NEXT_TO_A_NAME), onACard(Platform.KICK))
}
