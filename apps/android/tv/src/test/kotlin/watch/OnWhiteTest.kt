package io.github.kemurixd.lurk.android.tv.watch

import android.app.Application
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.tv.NOW
import io.github.kemurixd.lurk.android.tv.Pictured
import io.github.kemurixd.lurk.android.tv.TV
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

/** What stands on the video can be read however bright it is. Nothing is brighter than a white page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class OnWhiteTest {
    @get:Rule
    val compose = createComposeRule()

    private var video by mutableStateOf(Color.Black)

    private fun show(state: WatchUiState): Contrast {
        // The dot's ring stands still, or the two pictures would differ.
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Pictured {
                Box(Modifier.fillMaxSize().background(video)) {
                    TvWatch(state, onIntent = {}, onLeave = {}, hasPicture = true, now = { NOW })
                }
            }
        }
        return Contrast(picture(Color.Black), picture(Color.White), compose.density)
    }

    private fun picture(color: Color): PixelMap {
        compose.runOnUiThread { video = color }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        return compose.onRoot().captureToImage().toPixelMap()
    }

    private fun SemanticsNodeInteraction.place() = getUnclippedBoundsInRoot()

    private fun text(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).place()

    private fun assertRead(
        least: Float,
        measured: Map<String, Float>,
    ) = assertEquals("$measured", emptyMap<String, Float>(), measured.filterValues { it < least })

    /** As long as it can get, where the shade at the side doesn't help any more. */
    private val long =
        watched().copy(title = "A title that says all there is to say about this stream and then a little more")

    @Test
    fun whoIsOnAndForHowLong() {
        val shown = show(watching(stream = long))
        val channel = compose.onNodeWithContentDescription("Mossback", substring = true).place()
        val besideThePicture = channel.copy(left = channel.left + 60.dp)
        val firstLine = shown.parts(besideThePicture.copy(bottom = channel.top + 27.dp))
        val title = besideThePicture.copy(top = channel.top + 31.dp, right = channel.right - 1.dp)

        assertRead(
            TEXT,
            mapOf(
                "name" to shown.of(firstLine.first()),
                "viewers" to shown.of(firstLine.last()),
                "title" to shown.of(title),
                "time" to shown.of(text("3:46:12")),
            ),
        )
        assertRead(ICON, mapOf("logo" to shown.of(firstLine[1])))
    }

    @Test
    fun theButtons() {
        val shown = show(watching(WatchView.PAUSED))
        val back = text("Back to live")

        assertRead(TEXT, mapOf("Back to live" to shown.of(back)))
        assertRead(
            ICON,
            mapOf(
                "its icon" to shown.of(back.copy(left = back.left - 28.dp, right = back.left - 3.dp)),
                "Switch stream" to shown.of(compose.onNodeWithContentDescription("Switch stream").place()),
            ),
        )
    }

    @Test
    fun theOthersToSwitchTo() {
        val shown = show(watching(switching = true))
        val texts =
            Others.drop(1).flatMap { listOf(it.displayName, it.category!!.name) } + "Switch to"

        assertRead(TEXT, texts.associateWith { shown.of(text(it)) })
    }
}
