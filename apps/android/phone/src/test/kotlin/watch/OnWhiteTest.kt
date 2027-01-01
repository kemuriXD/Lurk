package io.github.kemurixd.lurk.android.phone.watch

import android.app.Application
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.phone.Pictured
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TEXT = 4.5f
private const val ICON = 3f
private const val SIDEWAYS = "w915dp-h412dp-land-xhdpi"

/** What stands on the video can be read however bright it is. Nothing is brighter than a white page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class OnWhiteTest {
    @get:Rule
    val compose = createComposeRule()

    private var video by mutableStateOf(Color.Black)
    private var state by mutableStateOf(watching(WatchView.PAUSED))

    private fun show(first: WatchUiState): Contrast {
        // The dot's ring stands still, or the two pictures would differ.
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        state = first
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Pictured {
                WatchScreen(
                    state,
                    onIntent = {},
                    onTurn = {},
                    hasPicture = true,
                    videoModifier = Modifier.background(video),
                    now = { NOW },
                    insets = WindowInsets(top = 50.dp),
                )
            }
        }
        return measure()
    }

    private fun measure() = Contrast(picture(Color.Black), picture(Color.White), compose.density)

    private fun picture(color: Color): PixelMap {
        compose.runOnUiThread { video = color }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        return compose.onRoot().captureToImage().toPixelMap()
    }

    private fun text(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun icon(name: String) = compose.onNodeWithContentDescription(name).getUnclippedBoundsInRoot()

    private fun assertRead(
        least: Float,
        measured: Map<String, Float>,
    ) = assertEquals("$measured", emptyMap<String, Float>(), measured.filterValues { it < least })

    private fun assertControlsAreRead(vararg icons: String) {
        val paused = show(watching(WatchView.PAUSED))
        val seen = (icons.toList() + "Play").associateWith { paused.of(icon(it)) }
        compose.runOnUiThread { state = watching(WatchView.PLAYING, behind = true) }
        // What is new isn't drawn yet in the first one.
        picture(Color.Black)
        val playing = measure()
        val texts = listOf("3:46:12", "Back to live").associateWith { playing.of(text(it)) }

        assertRead(ICON, seen + ("Pause" to playing.of(icon("Pause"))))
        assertRead(TEXT, texts)
    }

    @Test
    fun upright() = assertControlsAreRead("Close stream", "Full screen")

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun onASmallPhone() = assertControlsAreRead("Close stream", "Full screen")

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun onASmallPhoneSideways() = assertControlsAreRead("Close stream", "Exit full screen")

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun sideways() = assertControlsAreRead("Close stream", "Exit full screen")

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun whoIsOn() {
        val shown = show(watching(WatchView.PLAYING))
        val channel = icon("Mossback, Twitch, 4,200 viewers, Winter giveaway stream! !tactics !giveaway")
        val middle = channel.top + 23.dp
        val firstLine = shown.parts(channel.copy(bottom = middle))

        assertRead(
            TEXT,
            mapOf(
                "name" to shown.of(firstLine.first()),
                "viewers" to shown.of(firstLine.last()),
                "title" to shown.of(channel.copy(top = middle, right = channel.right - 1.dp)),
            ),
        )
        assertRead(ICON, mapOf("logo" to shown.of(firstLine[1])))
    }
}
