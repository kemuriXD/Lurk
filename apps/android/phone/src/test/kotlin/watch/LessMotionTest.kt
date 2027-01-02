package io.github.kemurixd.lurk.android.phone.watch

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import io.github.kemurixd.lurk.android.common.ui.FlightTags
import io.github.kemurixd.lurk.android.phone.PhoneApp
import io.github.kemurixd.lurk.android.phone.channel
import io.github.kemurixd.lurk.core.model.Platform
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val FRAME = 16L

/** Opening a stream where the viewer has turned the system's animations off. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-mdpi")
class LessMotionTest {
    private object Still : MotionDurationScale {
        override val scaleFactor = 0f
    }

    private val streams = List(20, ::channel).filter { it.channel.platform == Platform.TWITCH }
    private val app = PlayedApp(streams)
    private val compose = createAndroidComposeRule<ComponentActivity>(Still)

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(app).around(compose)

    private fun settle() =
        repeat(5) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(200)
        }

    private fun flying() =
        compose
            .onAllNodes(hasTestTag(FlightTags.PREVIEW), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .firstOrNull()
            ?.boundsInRoot

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun lessMotionFadesIn150() {
        compose.mainClock.autoAdvance = false
        compose.setContent { PhoneApp() }
        repeat(2) { settle() }
        compose.onNode(hasContentDescription("${streams[0].displayName},", substring = true)).performClick()
        var frames = 0
        repeat(40) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
            flying()?.let {
                frames++
                // From its second frame on, when it knows where to.
                if (frames > 3) assertEquals(412f, it.width, 1f)
            }
        }
        assertTrue("$frames frames", frames * FRAME in 150L..150L + 5 * FRAME)
    }
}
