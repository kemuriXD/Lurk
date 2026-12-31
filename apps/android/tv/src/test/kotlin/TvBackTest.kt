package io.github.kemurixd.lurk.android.tv

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.feature.browse.LivePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Back: first row, then the menu, then out of the app. A stream comes before all of them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val tv = TvScreen(compose)
    private val menu = TvSpot.Menu(TvPlace.BROWSE)

    /** Whether the system got the last press, which closes the app. */
    private fun back(): Boolean {
        var leaves = false
        compose.runOnIdle {
            leaves = !compose.activity.onBackPressedDispatcher.hasEnabledCallbacks()
            if (!leaves) compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()
        return leaves
    }

    private fun openWithStreams() {
        tv.model.onWatch = {}
        tv.model.openingEnded()
        tv.model.show(live())
        compose.setContent {
            LurkTheme {
                TvRoot(tv.model, follow = {}, now = NOW::toEpochMilliseconds) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .testTag("stream")
                            .focusRequester(focus)
                            .focusable(),
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun fromFarDownBackGoesToTheFirstRowThenTheMenuThenOut() {
        tv.open(live(120))
        tv.press(Key.DirectionDown, times = 20)
        tv.press(Key.DirectionRight, times = 2)
        tv.assertFocused(card(62))

        assertFalse(back())
        tv.assertFocused(card(2))
        assertEquals(92f, tv.top(2), 0.5f)
        assertFalse(back())
        tv.assertFocused(menu)
        assertTrue(back())
    }

    @Test
    fun aMessageGoesToTheMenu() {
        tv.open(noList(LivePage.Offline))
        assertFalse(back())
        tv.assertFocused(menu)
        assertTrue(back())
    }

    @Test
    fun fromTheHeaderBackGoesToTheMenu() {
        tv.open()
        tv.press(Key.DirectionUp)
        assertFalse(back())
        tv.assertFocused(menu)
    }

    @Test
    fun afterAStreamTheFocusIsOnItsCard() {
        openWithStreams()
        tv.press(Key.DirectionDown, times = 5)
        tv.press(Key.DirectionRight)
        tv.press(Key.DirectionCenter)
        compose.onNodeWithTag("stream").assertIsFocused()
        compose.onNodeWithTag(card(16).tag).assertDoesNotExist()
        // Leaving it is up to the stream.
        assertTrue(back())

        compose.runOnIdle { tv.model.streamClosed() }
        tv.assertFocused(card(16))
        assertEquals(92f, tv.top(16), 0.5f)
        tv.press(Key.DirectionDown)
        tv.assertFocused(card(19))
    }

    @Test
    fun ifItsChannelHasGoneTheCardInItsPlaceIsFocused() {
        openWithStreams()
        tv.press(Key.DirectionDown, times = 5)
        tv.press(Key.DirectionCenter)
        compose.runOnIdle { tv.model.streamClosed() }
        tv.show(live(streams = List(40, ::channel) - channel(15)))
        tv.assertFocused(card(16))
    }

    @Test
    fun theTimeAwayIsCountedFromTheScreen() {
        openWithStreams()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertNull(tv.model.followed)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertEquals(TvPlace.BROWSE, tv.model.followed)
        tv.press(Key.DirectionDown)
        tv.assertFocused(card(3))
    }
}
