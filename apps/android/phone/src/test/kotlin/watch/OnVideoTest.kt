package io.github.kemurixd.lurk.android.phone.watch

import android.app.Application
import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.phone.Pictured
import io.github.kemurixd.lurk.feature.player.WatchView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val SMALL = DpSize(360.dp, 800.dp)
private val SMALL_SIDEWAYS = DpSize(800.dp, 360.dp)

/** After this long the spinner is back where it was, on a whole number of frames. */
private const val SPINNER_ROUNDS = 3_600L

/** What lies over the video is on a picture, not on the page: the theme and very large text stop at its edge. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w920dp-h920dp-mdpi")
class OnVideoTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(watching(WatchView.PLAYING))
    private var size by mutableStateOf(SMALL)
    private var light by mutableStateOf(false)
    private var fontScale by mutableFloatStateOf(1f)

    @Before
    fun show() {
        // The dot's ring stands still, or no two pictures would be the same.
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Pictured(light, fontScale) {
                Box(Modifier.size(size)) {
                    WatchScreen(
                        state,
                        onIntent = {},
                        onTurn = {},
                        hasPicture = state.view != WatchView.STARTING,
                        // Black for the video, or the page would show through.
                        videoModifier = Modifier.testTag("picture").background(Color.Black),
                        now = { NOW },
                        insets = WindowInsets(top = 50.dp),
                    )
                }
            }
        }
        settle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(SPINNER_ROUNDS)
        compose.waitForIdle()
    }

    /** A new text size is measured a frame after it is composed, so it takes both. */
    private fun change(block: () -> Unit) {
        compose.runOnUiThread(block)
        settle()
        settle()
    }

    private fun SemanticsNodeInteraction.bounds(): DpRect = getUnclippedBoundsInRoot()

    private fun heightOf(text: String): Dp = compose.onNodeWithText(text, useUnmergedTree = true).bounds().height

    private fun picture(): Bitmap = compose.onNodeWithTag("picture").captureToImage().asAndroidBitmap()

    private fun DpRect.meets(other: DpRect) =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    @Test
    fun itLooksTheSameInTheLightTheme() {
        val states =
            WatchView.entries.map { watching(it) } + watching(WatchView.PLAYING, controls = false, buffering = true)
        for (shape in listOf(SMALL, SMALL_SIDEWAYS)) {
            for (shown in states) {
                change {
                    size = shape
                    state = shown
                    light = false
                }
                val dark = picture()

                change { light = true }

                assertTrue("${shown.view} at $shape", dark.sameAs(picture()))
            }
        }
    }

    @Test
    fun veryLargeTextStaysClearOfTheIcons() {
        change { fontScale = 2f }
        val lines =
            mapOf(
                WatchView.RECONNECTING to listOf("Reconnecting", "Reload"),
                WatchView.WONT_PLAY to
                    listOf("This stream won't play", "Twitch is not sending a picture right now", "Try again"),
                WatchView.ENDED to listOf("The stream has ended", "Go to channel"),
            )
        for ((view, texts) in lines) {
            change { state = watching(view) }
            val icons =
                listOf("Close stream", "Picture in picture", "Player settings")
                    .map { compose.onNodeWithContentDescription(it).bounds() }
            for (text in texts) {
                val line = compose.onNodeWithText(text, useUnmergedTree = true).bounds()
                icons.forEach { assertFalse("\"$text\" at $line lies on an icon at $it", line.meets(it)) }
            }
        }
    }

    @Test
    fun textOverTheVideoGrowsToALimitAndTheChannelGoesOn() {
        change { state = watching(WatchView.ENDED) }
        val message = heightOf("The stream has ended")

        change { fontScale = 1.2f }
        assertTrue(heightOf("The stream has ended") > message)

        change { fontScale = 1.35f }
        val limit = heightOf("The stream has ended")
        val channel = compose.onNodeWithContentDescription("Mossback", substring = true).bounds().height

        change { fontScale = 2f }
        assertEquals(limit, heightOf("The stream has ended"))
        assertTrue(compose.onNodeWithContentDescription("Mossback", substring = true).bounds().height > channel)
    }
}
