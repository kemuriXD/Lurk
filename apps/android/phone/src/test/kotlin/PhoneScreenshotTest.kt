package io.github.kemurixd.lurk.android.phone

import android.app.Application
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.WithOpening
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

/**
 * The phone's frames as they were signed off, drawn with made-up channels. Each is compared with its picture in
 * `src/test/snapshots`. Renders can differ a little between systems at the edges of letters, so a pixel may be off by a
 * hair and one in a thousand may differ before a check fails.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PHONE)
class PhoneScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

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
        capturePicture(name)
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

    /** The moments of the opening over the page it opens into, each named after its place in the movement. */
    @Test
    fun a1TheOpening() {
        aUsualDevice()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Pictured {
                WithOpening(raise = LOGO_RAISE) {
                    PhoneFrame(live(), onIntent = {}, onOpenStream = {}, insets = WindowInsets(top = STATUS_BAR))
                }
            }
        }
        compose.captureOpening("A1_opening")
    }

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
    fun a5Refreshing() {
        show(live(refreshing = true))
        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeDown(startY = centerY, endY = bottom) }
        settle()
        capture("A5_refreshing")
    }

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
