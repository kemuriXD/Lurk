package io.github.kemurixd.lurk.android.phone

import android.app.Application
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.ThresholdValidator
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w412dp-h915dp-xhdpi"
private const val SMALL = "w360dp-h800dp-xhdpi"

/** The height of the status bar in the drawings. */
private val STATUS_BAR = 50.dp

/** Stand-ins for previews, so that the pictures show no one. */
private val Pictures =
    listOf(0xFF2E4A62, 0xFF5B3A5E, 0xFF35584A, 0xFF6B4A34, 0xFF3F4270, 0xFF5E3440)

/**
 * The phone's frames as they were signed off, drawn with made-up channels. Each is compared with its picture in
 * `src/test/snapshots`. Renders can differ a little between systems at the edges of letters, so a pixel may be off by a
 * hair and one in a thousand may differ before a check fails.
 */
@OptIn(ExperimentalRoborazziApi::class, ExperimentalCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PHONE)
class PhoneScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val options =
        RoborazziOptions(
            compareOptions =
                RoborazziOptions.CompareOptions(
                    imageComparator = SimpleImageComparator(maxDistance = 0.01f),
                    resultValidator = ThresholdValidator(0.001f),
                ),
        )

    @Composable
    private fun Pictured(
        light: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        val previews =
            AsyncImagePreviewHandler { request ->
                val index =
                    request.data
                        .toString()
                        .substringAfterLast('/')
                        .substringBefore('.')
                        .toInt()
                ColorImage(Color(Pictures[index % Pictures.size]).toArgb(), width = 320, height = 180)
            }
        CompositionLocalProvider(
            LocalInspectionMode provides true,
            LocalAsyncImagePreviewHandler provides previews,
            LocalDensity provides Density(LocalDensity.current.density, fontScale),
        ) {
            LurkTheme(light, content)
        }
    }

    private fun show(
        live: TopLiveUiState,
        light: Boolean = false,
        fontScale: Float = 1f,
    ) {
        // A still clock, so that dots and spinners are caught at the same moment every time.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Pictured(light, fontScale) {
                PhoneFrame(live, onIntent = {}, onOpenStream = {}, insets = WindowInsets(top = STATUS_BAR))
            }
        }
        settle()
    }

    private fun settle() = compose.mainClock.advanceTimeBy(SETTLE_MILLIS)

    private fun capture(name: String) {
        captureScreenRoboImage("src/test/snapshots/$name.png", roborazziOptions = options)
    }

    private fun shoot(
        name: String,
        live: TopLiveUiState,
        light: Boolean = false,
        fontScale: Float = 1f,
    ) {
        show(live, light, fontScale)
        capture(name)
    }

    private fun quiet() = live(0, PlatformFilter.KICK, LivePage.Quiet(on = Platform.KICK, instead = Platform.TWITCH))

    private fun opening(
        name: String,
        atMillis: Long,
    ) {
        compose.mainClock.autoAdvance = false
        compose.setContent { Pictured { WithOpening { } } }
        compose.mainClock.advanceTimeBy(atMillis)
        capture(name)
    }

    @Test
    fun a1TheOpeningStarts() = opening("A1_opening", atMillis = 32)

    @Test
    fun a2TheFaceLooksOut() = opening("A2_opening_face", atMillis = 500)

    @Test
    fun a3Live() = shoot("A3_live", live())

    @Test
    @Config(qualifiers = SMALL)
    fun a3LiveOnASmallPhone() = shoot("A3_live_360", live())

    @Test
    fun a3LiveWithTextTwiceAsLarge() = shoot("A3_live_large_text", live(), fontScale = 2f)

    @Test
    fun a4ScrolledDown() {
        show(live())
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(
            hasContentDescription("${channel(8).displayName},", substring = true),
        )
        compose.mainClock.autoAdvance = false
        settle()
        capture("A4_scrolled")
    }

    @Test
    fun a5Refreshing() = shoot("A5_refreshing", live(refreshing = true))

    @Test
    fun a6FilterSheet() {
        show(live())
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("All").performClick()
        compose.waitForIdle()
        capture("A6_filter_sheet")
    }

    @Test
    fun a7Loading() = shoot("A7_loading", live(0, page = LivePage.Loading))

    @Test
    fun a8OneServiceDown() = shoot("A8_one_down", live(page = LivePage.Channels(notResponding = Platform.KICK)))

    @Test
    fun a9Offline() = shoot("A9_offline", live(0, page = LivePage.Offline))

    @Test
    @Config(qualifiers = SMALL)
    fun a9OfflineOnASmallPhone() = shoot("A9_offline_360", live(0, page = LivePage.Offline))

    @Test
    fun a10Quiet() = shoot("A10_quiet", quiet())

    @Test
    @Config(qualifiers = SMALL)
    fun a10QuietOnASmallPhone() = shoot("A10_quiet_360", quiet())

    @Test
    fun a11Following() {
        show(live())
        compose.onNodeWithText("Following").performClick()
        settle()
        capture("A11_following")
    }

    @Test
    fun a11FollowingWithTextTwiceAsLarge() {
        show(live(), fontScale = 2f)
        compose.onNodeWithText("Following").performClick()
        settle()
        capture("A11_following_large_text")
    }

    @Test
    fun a19LiveInTheLightTheme() = shoot("A19_live_light", live(), light = true)

    private companion object {
        const val SETTLE_MILLIS = 300L
    }
}
