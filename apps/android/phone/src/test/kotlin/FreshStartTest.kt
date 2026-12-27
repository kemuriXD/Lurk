package io.github.kemurixd.lurk.android.phone

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Duration.Companion.minutes

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class FreshStartTest {
    @get:Rule
    val compose = createComposeRule()

    private var now = 1_000L
    private var playing = false

    private val owner =
        object : LifecycleOwner {
            val registry = LifecycleRegistry.createUnsafe(this)
            override val lifecycle: Lifecycle get() = registry
        }

    private fun show() {
        owner.registry.currentState = Lifecycle.State.RESUMED
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                LurkTheme {
                    val places = rememberPhonePlaces()
                    FreshStart(places, playing = { playing }, now = { now })
                    PhoneFrame(live(), onIntent = {}, onOpenStream = {}, places = places)
                }
            }
        }
    }

    private fun row(index: Int) = hasContentDescription("${channel(index).displayName},", substring = true)

    private fun awayFor(millis: Long) {
        compose.runOnIdle { owner.registry.currentState = Lifecycle.State.CREATED }
        now += millis
        compose.runOnIdle { owner.registry.currentState = Lifecycle.State.RESUMED }
        compose.waitForIdle()
    }

    private fun scrollDownThenGoToFollowing() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(row(12))
        compose.onNodeWithText("Following").performClick()
    }

    @Test
    fun afterHalfAnHourAwayItOpensBrowseAtTheTop() {
        show()
        scrollDownThenGoToFollowing()

        awayFor(30.minutes.inWholeMilliseconds)

        compose.onNodeWithText("Live channels").assertIsDisplayed()
        compose.onNode(row(0)).assertIsDisplayed()
    }

    @Test
    fun aMinuteSoonerItIsWhereYouLeftIt() {
        show()
        scrollDownThenGoToFollowing()

        awayFor(29.minutes.inWholeMilliseconds)

        compose.onNodeWithText("Your channels, in one place").assertIsDisplayed()
        compose.onNodeWithText("Browse").performClick()
        compose.onNode(row(12)).assertIsDisplayed()
    }

    @Test
    fun withAStreamPlayingItStaysWhereYouLeftIt() {
        playing = true
        show()
        scrollDownThenGoToFollowing()

        awayFor(60.minutes.inWholeMilliseconds)

        compose.onNodeWithText("Your channels, in one place").assertIsDisplayed()
    }
}
