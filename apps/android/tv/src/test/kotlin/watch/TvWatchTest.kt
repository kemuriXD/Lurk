package io.github.kemurixd.lurk.android.tv.watch

import android.app.Application
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import io.github.kemurixd.lurk.android.common.ui.Press
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.tv.NOW
import io.github.kemurixd.lurk.android.tv.TV
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LINE_IN_CHAT = "a line in chat"

/** What the remote does in each view of a stream, one press at a time. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvWatchTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(watching())
    private val asked = mutableListOf<WatchIntent>()
    private var left = 0
    private var hasChat by mutableStateOf(true)

    /** Past the chat button, which comes before it. */
    private val toSwitch = listOf(Key.DirectionRight, Key.DirectionRight)

    private fun open(first: WatchUiState) {
        state = first
        // Spinners never come to rest.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LurkTheme {
                TvWatch(
                    state,
                    asked::add,
                    onLeave = { left++ },
                    hasPicture = true,
                    now = { NOW },
                    hasChat = hasChat,
                    onChat = { hasChat = !hasChat },
                    chat = { Text(LINE_IN_CHAT) },
                )
            }
        }
        settle()
    }

    /** The page tells the remote of a new state only once it is drawn, and that is a change of its own. */
    private fun settle() =
        repeat(2) {
            compose.mainClock.advanceTimeBy(200)
            compose.waitForIdle()
        }

    private fun show(next: WatchUiState) {
        compose.runOnUiThread { state = next }
        settle()
    }

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        settle()
    }

    private fun press(keys: List<Key>) = keys.forEach(::press)

    /** What was asked since the last time, without the word that somebody is there. */
    private fun asked(): List<WatchIntent> = asked.filter { it != WatchIntent.Press }.also { asked.clear() }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun assertFocused(spot: WatchSpot) =
        assertEquals(
            spot.tag,
            compose
                .onNode(isFocused(), useUnmergedTree = true)
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.TestTag),
        )

    private fun assertNamed(
        name: String,
        shown: Boolean,
    ) = if (shown) compose.onNodeWithText(name).assertExists() else compose.onNodeWithText(name).assertDoesNotExist()

    private fun tile(index: Int) = WatchSpot.Tile(Others[index].key)

    @Test
    fun theFirstPressOnlyShowsTheControls() {
        listOf(Key.DirectionCenter, Key.DirectionRight, Key.DirectionDown, Key.Enter).forEachIndexed { index, key ->
            if (index == 0) open(watching(controls = false)) else show(watching(controls = false))
            assertFocused(WatchSpot.Picture)

            press(key)

            assertEquals(listOf(WatchIntent.Press), asked)
            asked.clear()
            show(watching())
            assertFocused(WatchSpot.PlayPause)
        }
    }

    @Test
    fun aHeldArrowThatShowedTheControlsMovesNothing() {
        open(watching(controls = false))
        compose.runOnUiThread { key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT) }
        show(watching())
        compose.runOnUiThread {
            key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, repeat = 1)
            key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT)
        }
        settle()
        assertFocused(WatchSpot.PlayPause)
        press(toSwitch)
        assertFocused(WatchSpot.Switch)
    }

    private fun key(
        action: Int,
        code: Int,
        repeat: Int = 0,
    ) = compose.activity.dispatchKeyEvent(KeyEvent(0, 0, action, code, repeat))

    @Test
    fun theFocusComesBackToTheButtonLastUsed() {
        open(watching())
        press(toSwitch)
        show(watching(controls = false))
        assertFocused(WatchSpot.Picture)

        press(Key.DirectionCenter)
        show(watching())

        assertFocused(WatchSpot.Switch)
        assertEquals(emptyList<WatchIntent>(), asked())
    }

    @Test
    fun onlyTheHighlightedButtonShowsItsName() {
        open(watching())
        assertNamed("Pause", shown = true)
        assertNamed("Switch stream", shown = false)
        compose.onNodeWithContentDescription("Switch stream").assertExists()

        press(toSwitch)

        assertNamed("Pause", shown = false)
        assertNamed("Switch stream", shown = true)
    }

    @Test
    fun backToLiveIsNextToPlayAndLeavesTheFocusOnAButton() {
        open(watching(behind = true))
        assertNamed("Pause", shown = true)
        // Drawn with its name, also when the focus is elsewhere.
        assertNamed("Back to live", shown = true)
        press(Key.DirectionRight)
        assertFocused(WatchSpot.BackToLive)
        press(Key.DirectionCenter)
        assertEquals(listOf(WatchIntent.BackToLive), asked())

        show(watching())
        assertFocused(WatchSpot.PlayPause)
        show(watching(behind = true))
        assertFocused(WatchSpot.PlayPause)
    }

    /** The remote has a button of its own for that, so the focus can be anywhere. */
    @Test
    fun aPauseTakesBackToLiveAwayAndLeavesTheFocusOnPlay() {
        open(watching(behind = true))
        press(Key.DirectionRight)
        assertFocused(WatchSpot.BackToLive)

        show(watching(WatchView.PAUSED))

        compose.onNodeWithText("Back to live").assertDoesNotExist()
        assertFocused(WatchSpot.PlayPause)
        press(toSwitch)
        assertFocused(WatchSpot.Switch)
    }

    @Test
    fun whatIsNotReadyIsSkipped() {
        open(watching())
        listOf("Follow", "Player settings").forEach {
            compose.onNodeWithContentDescription(it).assertIsNotEnabled()
        }
        press(Key.DirectionRight)
        assertFocused(WatchSpot.Chat)
        press(Key.DirectionRight)
        assertFocused(WatchSpot.Switch)
        press(Key.DirectionRight)
        assertFocused(WatchSpot.Switch)
        press(listOf(Key.DirectionLeft, Key.DirectionLeft))
        assertFocused(WatchSpot.PlayPause)
    }

    @Test
    fun theChatButtonHidesChatAndShowsItAgain() {
        open(watching())
        compose.onNodeWithText(LINE_IN_CHAT).assertExists()

        press(listOf(Key.DirectionRight, Key.DirectionCenter))
        compose.onNodeWithText(LINE_IN_CHAT).assertDoesNotExist()
        compose.onNodeWithText("Show chat").assertExists()

        press(Key.DirectionCenter)
        compose.onNodeWithText(LINE_IN_CHAT).assertExists()
        compose.onNodeWithText("Hide chat").assertExists()
        assertFocused(WatchSpot.Chat)
        assertEquals(emptyList<WatchIntent>(), asked())
    }

    @Test
    fun chatStaysWithoutTheControlsAndMakesWayForAStreamThatIsOver() {
        open(watching(controls = false))
        compose.onNodeWithText(LINE_IN_CHAT).assertExists()
        show(watching(WatchView.RECONNECTING))
        compose.onNodeWithText(LINE_IN_CHAT).assertExists()
        show(watching(WatchView.ENDED))
        compose.onNodeWithText(LINE_IN_CHAT).assertDoesNotExist()
    }

    /** Its place is where chat begins. */
    @Test
    fun theRunningTimeGivesWayToChat() {
        open(watching())
        compose.onNodeWithText("3:46:12").assertDoesNotExist()
        press(listOf(Key.DirectionRight, Key.DirectionCenter))
        compose.onNodeWithText("3:46:12").assertExists()
    }

    @Test
    fun everyPressKeepsTheControlsLonger() {
        open(watching())
        press(Key.DirectionUp)
        assertEquals(listOf(WatchIntent.Press), asked)
    }

    @Test
    fun theRemotesOwnKeyPausesWhileTheControlsAreHidden() {
        open(watching(controls = false))
        press(Key.MediaPlayPause)
        assertEquals(listOf(WatchIntent.PlayPause), asked())
    }

    @Test
    fun heldKeysPressOnce() {
        open(watching())
        compose.runOnUiThread {
            listOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE).forEach { code ->
                repeat(5) { key(KeyEvent.ACTION_DOWN, code, repeat = it) }
                key(KeyEvent.ACTION_UP, code)
            }
        }
        settle()
        assertEquals(listOf(WatchIntent.PlayPause, WatchIntent.PlayPause), asked())
    }

    @Test
    fun aKeyThatWentDownBeforeTheStreamOpenedPressesNothing() {
        open(watching())
        compose.runOnUiThread { key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER) }
        settle()
        assertEquals(emptyList<WatchIntent>(), asked())
    }

    @Test
    fun backClosesTheTilesThenHidesTheControlsThenLeaves() {
        open(watching(switching = true))
        back()
        assertEquals(listOf(WatchIntent.ShowSwitch(false)), asked())
        show(watching())
        back()
        assertEquals(listOf(WatchIntent.Tap), asked())
        assertEquals(0, left)
        show(watching(controls = false))
        back()
        assertEquals(listOf(WatchIntent.Close), asked())
        assertEquals(1, left)
    }

    @Test
    fun whereTheControlsCannotHideBackLeaves() {
        val views = WatchView.entries - WatchView.PLAYING
        open(watching(views.first()))
        views.forEachIndexed { index, view ->
            show(watching(view))
            back()
            assertEquals("$view", listOf(WatchIntent.Close), asked())
            assertEquals("$view", index + 1, left)
        }
    }

    @Test
    fun backClosesTheTilesOfAPausedStreamFirst() {
        open(watching(WatchView.PAUSED, switching = true))
        back()
        assertEquals(listOf(WatchIntent.ShowSwitch(false)), asked())
        assertEquals(0, left)
    }

    @Test
    fun theTilesTakeThePlaceOfTheButtons() {
        open(watching())
        press(toSwitch + Key.DirectionCenter)
        assertEquals(listOf(WatchIntent.ShowSwitch(true)), asked())

        show(watching(switching = true))
        compose.onNodeWithTag(WatchSpot.PlayPause.tag).assertDoesNotExist()
        assertFocused(tile(0))
        press(Key.DirectionLeft)
        assertFocused(tile(0))
        press(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight))
        assertFocused(tile(3))
        press(listOf(Key.DirectionUp, Key.DirectionLeft, Key.DirectionCenter))
        assertEquals(listOf(WatchIntent.SwitchTo(Others[2])), asked())
    }

    @Test
    fun closedTilesGiveTheFocusBackToTheirButtonAndOpenAtTheFirst() {
        open(watching())
        press(toSwitch)
        show(watching(switching = true))
        press(Key.DirectionRight)
        show(watching())
        assertFocused(WatchSpot.Switch)
        show(watching(switching = true))
        assertFocused(tile(0))
    }

    @Test
    fun tilesThatAreStillComingTakeTheFocusWhenTheyAreThere() {
        open(watching(switching = true, others = emptyList()))
        press(listOf(Key.DirectionCenter, Key.DirectionRight))
        assertEquals(emptyList<WatchIntent>(), asked())
        show(watching(switching = true))
        assertFocused(tile(0))
    }

    @Test
    fun aStreamOnItsWayHasNothingToPress() {
        open(watching(WatchView.STARTING))
        compose.onNodeWithTag(WatchSpot.PlayPause.tag).assertDoesNotExist()
        press(listOf(Key.DirectionCenter, Key.DirectionDown, Key.DirectionRight))
        assertEquals(emptyList<WatchIntent>(), asked)
    }

    @Test
    fun aStreamThatReconnectsCanBeReloaded() {
        open(watching(WatchView.RECONNECTING))
        assertFocused(WatchSpot.Answer)
        press(listOf(Key.DirectionDown, Key.DirectionCenter))
        assertEquals(listOf(WatchIntent.Reload), asked)
    }

    @Test
    fun aStreamThatWontPlayCanBeTriedAgainOrLeftForAnother() {
        open(watching(WatchView.WONT_PLAY))
        assertFocused(WatchSpot.Answer)
        press(Key.DirectionCenter)
        assertEquals(listOf(WatchIntent.TryAgain), asked())
        press(listOf(Key.DirectionDown, Key.DirectionRight))
        assertFocused(tile(1))
        press(Key.DirectionUp)
        assertFocused(WatchSpot.Answer)
        press(Key.DirectionDown)
        assertFocused(tile(1))
        press(Key.DirectionCenter)
        assertEquals(listOf(WatchIntent.SwitchTo(Others[1])), asked())
    }

    @Test
    fun afterTheEndTheFocusStartsOnTheFirstTile() {
        open(watching(switching = true))
        press(Key.DirectionRight)
        show(watching(WatchView.ENDED, others = emptyList()))
        assertFocused(WatchSpot.Picture)
        show(watching(WatchView.ENDED))
        assertFocused(tile(0))
        compose.onNodeWithText("Go to channel").assertIsNotEnabled()
        press(Key.DirectionUp)
        assertFocused(tile(0))
        press(Key.MediaPlayPause)
        assertEquals(emptyList<WatchIntent>(), asked())
    }

    @Test
    fun aScreenReaderCanMoveTheFocusAndPress() {
        open(watching())
        compose.onNodeWithTag(WatchSpot.Switch.tag).performSemanticsAction(SemanticsActions.RequestFocus)
        settle()
        assertFocused(WatchSpot.Switch)
        compose.onNodeWithTag(WatchSpot.PlayPause.tag).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertEquals(listOf(WatchIntent.PlayPause), asked())
        show(watching(controls = false))
        compose.onNodeWithTag(WatchSpot.Picture.tag).performSemanticsAction(SemanticsActions.OnClick)
        assertFalse(asked.isEmpty())
    }

    @Test
    fun theControlsGoSlowly() {
        open(watching())
        compose.runOnUiThread { state = watching(controls = false) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(224)
        compose.onNodeWithTag(WatchSpot.PlayPause.tag).assertExists()
        compose.mainClock.advanceTimeBy(96)
        compose.onNodeWithTag(WatchSpot.PlayPause.tag).assertDoesNotExist()
    }

    @Test
    fun theButtonGivesWayWhileTheKeyIsHeldDown() {
        open(watching())
        val before = height(WatchSpot.PlayPause)

        compose.runOnUiThread { key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER) }
        settle()
        assertEquals(Press.BUTTON, height(WatchSpot.PlayPause) / before, 0.01f)
        assertEquals(before, height(WatchSpot.Switch), 0f)

        compose.runOnUiThread { key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER) }
        settle()
        assertEquals(before, height(WatchSpot.PlayPause), 0.1f)
    }

    private fun height(spot: WatchSpot): Float =
        compose
            .onNodeWithTag(spot.tag)
            .fetchSemanticsNode()
            .boundsInRoot.height
}
