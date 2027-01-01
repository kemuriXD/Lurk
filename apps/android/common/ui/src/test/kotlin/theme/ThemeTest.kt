package io.github.kemurixd.lurk.android.common.ui.theme

import android.app.Application
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.ui.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private val textStyles: List<TextStyle> =
        listOf(TextTokens.Phone, TextTokens.Tv).flatMap { group ->
            group.javaClass.methods
                .filter { it.returnType == TextStyle::class.java && it.parameterCount == 0 }
                .map { it.invoke(group) as TextStyle }
        }

    private fun used(light: Boolean?): ColorTokens {
        lateinit var colors: ColorTokens
        compose.setContent {
            if (light == null) {
                LurkTheme { colors = Tokens.color }
            } else {
                LurkTheme(light = light) { colors = Tokens.color }
            }
        }
        compose.waitForIdle()
        return colors
    }

    @Test
    fun darkHasTheSignedOffColours() {
        with(Tokens.dark) {
            assertEquals(Color(0xFF0E0F11), background)
            assertEquals(Color(0xFF14161A), surfaceLow)
            assertEquals(Color(0xFF1A1C20), surface)
            assertEquals(Color(0xFF26292F), surfaceHigh)
            assertEquals(Color(0xFFF4F5F7), text)
            assertEquals(Color(0xFFA0A6B0), textQuiet)
            assertEquals(Color(0xFF4FD1DE), accent)
            assertEquals(Color(0xFF06262B), onAccent)
            assertEquals(Color(0xFFFF5252), live)
            assertEquals(Color(0xFF9146FF), twitch)
            assertEquals(Color(0xFF53FC18), kick)
            assertEquals(Color(0xFFA970FF), twitchLogo)
            assertEquals(Color(0xFF53FC18), kickLogo)
        }
    }

    @Test
    fun lightHasTheColoursOfTheLightSample() {
        with(Tokens.light) {
            assertEquals(Color(0xFFF7F8FA), background)
            assertEquals(Color(0xFFFFFFFF), surface)
            assertEquals(Color(0xFFE6E9ED), surfaceHigh)
            assertEquals(Color(0xFF14161A), text)
            assertEquals(Color(0xFF5B626D), textQuiet)
            assertEquals(Color(0xFF0F6B78), accent)
            assertEquals(Color(0xFFFF5252), live)
            assertEquals(Color(0xFF9146FF), twitch)
            assertEquals(Color(0xFF53FC18), kick)
            assertEquals(Color(0xFF9146FF), twitchLogo)
            assertEquals(Color(0xFF1F9A00), kickLogo)
        }
    }

    @Test
    fun theWindowHasTheBackgroundColourBeforeTheFirstFrame() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(Tokens.dark.background, Color(context.getColor(R.color.window_background)))
    }

    @Test
    fun startsDark() = assertEquals(Tokens.dark, used(light = null))

    @Test
    fun lightUsesTheLightColours() = assertEquals(Tokens.light, used(light = true))

    @Test
    fun everyTextStyleIsGeist() {
        assertTrue(textStyles.size > 20)
        textStyles.forEach { assertEquals(Geist, it.fontFamily) }
    }

    @Test
    fun geistIsReallyLoaded() {
        val resolver = createFontFamilyResolver(ApplicationProvider.getApplicationContext())
        val faces =
            listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
                resolver.resolve(Geist, it).value as Typeface
            }
        assertEquals(faces.size, faces.toSet().size)
        assertNotEquals(Typeface.DEFAULT, faces.first())
    }

    @Test
    fun textSizesFollowTheDrawings() {
        with(TextTokens.Phone.name) {
            assertEquals(17.sp, fontSize)
            assertEquals(FontWeight.SemiBold, fontWeight)
            assertEquals(1.3.em, lineHeight)
        }
        assertEquals(14.sp, TextTokens.Phone.detail.fontSize)
        assertEquals((-0.02).em, TextTokens.Tv.page.letterSpacing)
    }
}
