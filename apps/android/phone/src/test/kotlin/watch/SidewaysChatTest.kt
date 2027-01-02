package io.github.kemurixd.lurk.android.phone.watch

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.app.ShownChat
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.SidewaysChat
import io.github.kemurixd.lurk.feature.chat.ChatConnection
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.chat.ChatSettingsIntent
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchView
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val SIDEWAYS = DpSize(915.dp, 412.dp)
private val UPRIGHT = DpSize(412.dp, 915.dp)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w920dp-h920dp-mdpi")
class SidewaysChatTest {
    @get:Rule
    val compose = createComposeRule()

    private val lines = MutableStateFlow(ChatUiState(rows = Said, connection = ChatConnection.CONNECTED))
    private val settings = MutableStateFlow(ChatSettings())
    private val sent = mutableListOf<WatchIntent>()
    private var state by mutableStateOf(watching(WatchView.PLAYING))
    private var size by mutableStateOf(SIDEWAYS)

    private fun keep(intent: ChatIntent) {
        when (intent) {
            is ChatSettingsIntent.SetSideways -> settings.value = settings.value.copy(sideways = intent.chat)
            is ChatSettingsIntent.SetSidewaysWidth -> settings.value = settings.value.copy(sidewaysWidth = intent.width)
            else -> error("Nobody asked for $intent")
        }
    }

    private fun show(first: ChatSettings = ChatSettings()) {
        settings.value = first
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LurkTheme {
                Box(Modifier.size(size)) {
                    WatchScreen(
                        state,
                        onIntent = sent::add,
                        onTurn = {},
                        hasPicture = true,
                        videoModifier = Modifier.testTag("picture"),
                        now = { NOW },
                        insets = WindowInsets(top = 50.dp),
                        chat = ShownChat(lines, settings, onIntent = ::keep),
                    )
                }
            }
        }
        settle()
    }

    private fun settle() =
        repeat(2) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(600)
        }

    private fun assertAcross(
        tag: String,
        left: Float,
        right: Float,
    ) {
        val bounds = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        assertEquals("left of $tag", left, bounds.left.value, 1f)
        assertEquals("right of $tag", right, bounds.right.value, 1f)
    }

    private fun press(label: String) {
        compose.onNodeWithContentDescription(label).performClick()
        settle()
    }

    private fun assertNoChat() = compose.onAllNodesWithTag(WatchTags.CHAT).assertCountEquals(0)

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun thePictureMakesRoomForChat() {
        show()
        assertAcross("picture", left = 44f, right = 603f)
        assertAcross(WatchTags.CHAT, left = 603f, right = 915f)
        val exit = compose.onNodeWithContentDescription("Exit full screen").getUnclippedBoundsInRoot()
        assertEquals(583f, exit.right.value, 1f)
    }

    @Test
    fun overThePictureItIsLeftAsLargeAsItWas() {
        show(ChatSettings(sideways = SidewaysChat.OVER))
        assertAcross("picture", left = 0f, right = 915f)
        assertAcross(WatchTags.CHAT, left = 603f, right = 915f)
    }

    /** The way to its settings is with the other buttons on the picture then. */
    @Test
    fun overThePictureNothingIsWrittenUntilTheControlsAreUp() {
        state = watching(WatchView.PLAYING, controls = false)
        show(ChatSettings(sideways = SidewaysChat.OVER))
        compose.onAllNodesWithText("Sign in to chat").assertCountEquals(0)

        state = watching(WatchView.PLAYING)
        settle()
        compose.onAllNodesWithText("Sign in to chat").assertCountEquals(1)
    }

    @Test
    fun itsButtonPutsItOverThePictureThenAwayThenBack() {
        show()
        press("Chat over the video")
        assertEquals(SidewaysChat.OVER, settings.value.sideways)
        press("Hide chat")
        assertEquals(SidewaysChat.HIDDEN, settings.value.sideways)
        assertNoChat()
        assertAcross("picture", left = 0f, right = 915f)
        press("Show chat")
        assertEquals(SidewaysChat.BESIDE, settings.value.sideways)
    }

    @Test
    fun twoTapsHideChatAndBringItBackWhereItWas() {
        show(ChatSettings(sideways = SidewaysChat.OVER))
        compose.onNodeWithTag("picture").performTouchInput { doubleClick(Offset(200f, 100f)) }
        settle()
        assertEquals(SidewaysChat.HIDDEN, settings.value.sideways)
        compose.onNodeWithTag("picture").performTouchInput { doubleClick(Offset(200f, 100f)) }
        settle()
        assertEquals(SidewaysChat.OVER, settings.value.sideways)
        assertEquals(emptyList<WatchIntent>(), sent)

        compose.onNodeWithTag("picture").performTouchInput { click(Offset(200f, 100f)) }
        settle()
        assertEquals(listOf<WatchIntent>(WatchIntent.Tap), sent)
    }

    /** Or it stays connected for nobody. */
    @Test
    fun hiddenItIsNotReadUntilThePhoneIsUprightAgain() {
        show()
        assertEquals(1, lines.subscriptionCount.value)
        press("Chat over the video")
        press("Hide chat")
        assertEquals(0, lines.subscriptionCount.value)

        size = UPRIGHT
        settle()
        assertEquals(1, lines.subscriptionCount.value)
    }

    private fun drag(
        by: Float,
        holds: Long = 700,
    ) {
        val edge = compose.onNodeWithContentDescription("Width of chat")
        edge.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(holds)
        repeat(10) { edge.performTouchInput { moveBy(Offset(by / 10, 0f)) } }
        edge.performTouchInput { up() }
        settle()
    }

    @Test
    fun holdingItsEdgeMakesItWiderOrNarrower() {
        show()
        drag(by = -50f)
        assertEquals(362, settings.value.sidewaysWidth)
        assertAcross("picture", left = 44f, right = 553f)
        assertAcross(WatchTags.CHAT, left = 553f, right = 915f)

        drag(by = 80f)
        assertEquals(282, settings.value.sidewaysWidth)
    }

    @Test
    fun itsWidthHasLimits() {
        show(ChatSettings(sideways = SidewaysChat.OVER))
        drag(by = -400f)
        assertEquals(412, settings.value.sidewaysWidth)
        drag(by = 400f)
        assertEquals(240, settings.value.sidewaysWidth)
    }

    /** One from a larger screen, or from before the limits. */
    @Test
    fun aKeptWidthThatDoesNotFitIsBroughtInside() {
        show(ChatSettings(sidewaysWidth = 900))
        assertAcross(WatchTags.CHAT, left = 915f - 411.75f, right = 915f)
    }

    @Test
    fun brushingItsEdgeChangesNothing() {
        show()
        drag(by = -50f, holds = 50)
        assertEquals(null, settings.value.sidewaysWidth)
    }
}
