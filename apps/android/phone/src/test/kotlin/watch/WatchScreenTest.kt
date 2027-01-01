package io.github.kemurixd.lurk.android.phone.watch

import android.app.Application
import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import io.github.kemurixd.lurk.android.common.ui.Press
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Duration.Companion.seconds

private val UPRIGHT = DpSize(412.dp, 915.dp)
private val SIDEWAYS = DpSize(915.dp, 412.dp)

/** Large enough to hold the page upright and sideways. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w920dp-h920dp-mdpi")
class WatchScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val sent = mutableListOf<WatchIntent>()
    private val turns = mutableListOf<Way>()
    private var hasPicture by mutableStateOf(true)
    private var now = NOW
    private var state by mutableStateOf(watching(WatchView.PLAYING))

    private fun show(
        shown: WatchUiState = watching(WatchView.PLAYING),
        size: DpSize = UPRIGHT,
    ) {
        state = shown
        // A spinner never comes to rest.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LurkTheme {
                Box(Modifier.size(size)) {
                    WatchScreen(
                        state,
                        onIntent = { sent += it },
                        onTurn = { turns += it },
                        hasPicture = hasPicture,
                        videoModifier = Modifier.testTag("picture"),
                        now = { now },
                        insets = WindowInsets(top = 50.dp),
                    )
                }
            }
        }
        settle()
    }

    private fun settle() = compose.mainClock.advanceTimeBy(500)

    private fun picture() = compose.onNodeWithTag("picture")

    private fun press(label: String) {
        compose.onNodeWithContentDescription(label).performClick()
        settle()
    }

    @Test
    fun aTapOnThePictureShowsOrHidesTheControls() {
        show()
        picture().performTouchInput { click(Offset(width / 4f, height / 2f)) }
        settle()
        assertEquals(listOf<WatchIntent>(WatchIntent.Tap), sent)

        state = watching(WatchView.PLAYING, controls = false)
        settle()
        compose.onAllNodesWithContentDescription("Pause").assertCountEquals(0)
        compose.onAllNodesWithText("3:46:12").assertCountEquals(0)
        // What is on is always there.
        compose.onNodeWithContentDescription("Mossback", substring = true).assertIsDisplayed()

        picture().performTouchInput { click() }
        settle()
        assertEquals(listOf<WatchIntent>(WatchIntent.Tap, WatchIntent.Tap), sent)
    }

    /** Width and height of what is white in the button with this [label]. */
    private fun drawn(label: String): Pair<Int, Int> {
        val button = compose.onNodeWithContentDescription(label).captureToImage().asAndroidBitmap()
        val ink =
            (0 until button.width).flatMap { x ->
                (0 until button.height).filter { y -> Color.red(button.getPixel(x, y)) > 127 }.map { y -> x to y }
            }
        return ink.maxOf { it.first } - ink.minOf { it.first } + 1 to
            ink.maxOf { it.second } - ink.minOf { it.second } + 1
    }

    private fun assertDrawn(
        label: String,
        width: Int,
        height: Int,
    ) {
        val (isWide, isHigh) = drawn(label)
        assertEquals("width of $label", width.toFloat(), isWide.toFloat(), 1f)
        assertEquals("height of $label", height.toFloat(), isHigh.toFloat(), 1f)
    }

    @Test
    fun pauseAndPlayAreAsLargeAsDrawn() {
        show()
        assertDrawn("Pause", width = 26, height = 32)

        state = watching(WatchView.PAUSED)
        settle()
        assertDrawn("Play", width = 25, height = 32)
    }

    @Test
    fun sidewaysPauseAndPlayAreLarger() {
        show(size = SIDEWAYS)
        assertDrawn("Pause", width = 31, height = 38)

        state = watching(WatchView.PAUSED)
        settle()
        assertDrawn("Play", width = 30, height = 38)
    }

    @Test
    fun sidewaysNothingIsLeftOverThePictureOnceTheyAreHidden() {
        show(watching(WatchView.PLAYING, controls = false), SIDEWAYS)

        compose.onAllNodesWithContentDescription("Mossback", substring = true).assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Close stream").assertCountEquals(0)
    }

    @Test
    fun theArrowLeaves() {
        show()

        press("Close stream")

        assertEquals(listOf<WatchIntent>(WatchIntent.Close), sent)
    }

    @Test
    fun swipingThePictureDownLeavesAndNothingElse() {
        show()

        picture().performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.9f) }
        settle()

        assertEquals(listOf<WatchIntent>(WatchIntent.Close), sent)
    }

    @Test
    fun itCanStartOnAButtonAndSidewaysToo() {
        show(size = SIDEWAYS)

        compose.onNodeWithContentDescription("Pause").performTouchInput {
            swipeDown(
                startY = centerY,
                endY =
                    centerY + 200f,
            )
        }
        settle()

        assertEquals(listOf<WatchIntent>(WatchIntent.Close), sent)
    }

    @Test
    fun aSwipeUpOrATinyOneDoesNothing() {
        show()

        picture().performTouchInput { swipeUp(startY = height * 0.9f, endY = height * 0.2f) }
        picture().performTouchInput { swipeDown(startY = height * 0.5f, endY = height * 0.5f + 25f) }
        settle()

        assertEquals(emptyList<WatchIntent>(), sent)
    }

    @Test
    fun theButtonSaysPlayOnlyWhilePaused() {
        show()
        press("Pause")
        state = watching(WatchView.PAUSED)
        settle()
        compose.onAllNodesWithContentDescription("Pause").assertCountEquals(0)
        press("Play")

        assertEquals(listOf<WatchIntent>(WatchIntent.PlayPause, WatchIntent.PlayPause), sent)
    }

    @Test
    fun backToLiveIsOfferedOnlyOnceItHasFallenBehind() {
        show()
        compose.onAllNodesWithText("Back to live").assertCountEquals(0)

        state = watching(WatchView.PAUSED)
        settle()
        compose.onAllNodesWithText("Back to live").assertCountEquals(0)

        state = watching(WatchView.PLAYING, behind = true)
        settle()
        compose.onNodeWithText("Back to live").performClick()

        assertEquals(listOf<WatchIntent>(WatchIntent.BackToLive), sent)
    }

    private fun assertNothingMoves(size: DpSize) {
        show(size = size)

        fun places(button: String) =
            listOf(
                compose.onNodeWithContentDescription(button),
                compose.onNodeWithText("3:46:12"),
                compose.onNodeWithContentDescription("Full screen", substring = true, ignoreCase = true),
            ).map { it.getUnclippedBoundsInRoot() }
        val playing = places("Pause")

        state = watching(WatchView.PAUSED)
        settle()

        assertEquals(playing, places("Play"))

        state = watching(WatchView.PLAYING, behind = true)
        settle()

        compose.onNodeWithText("Back to live").assertIsDisplayed()
        assertEquals(playing, places("Pause"))
    }

    @Test
    fun nothingMovesOnPausingOrFallingBehind() = assertNothingMoves(UPRIGHT)

    @Test
    fun norSideways() = assertNothingMoves(SIDEWAYS)

    /** It is higher than the row it stands in. */
    @Test
    fun backToLiveCanBePressedAtItsEdges() {
        show(watching(WatchView.PLAYING, behind = true))
        val button = compose.onNodeWithText("Back to live")
        assertEquals(28f, button.getUnclippedBoundsInRoot().height.value, 0.5f)

        button.performTouchInput { click(Offset(centerX, 1f)) }
        button.performTouchInput { click(Offset(centerX, height - 2f)) }

        assertEquals(List(2) { WatchIntent.BackToLive }, sent)
    }

    @Test
    fun reloadIsOfferedWhileReconnecting() {
        show(watching(WatchView.RECONNECTING))

        compose.onNodeWithText("Reconnecting").assertIsDisplayed()
        compose.onNodeWithText("Reload").performClick()

        assertEquals(listOf<WatchIntent>(WatchIntent.Reload), sent)
    }

    @Test
    fun aStreamThatWontPlayNamesTheServiceAndCanBeTriedAgain() {
        show(watching(WatchView.WONT_PLAY, platform = Platform.KICK), SIDEWAYS)

        compose.onNodeWithText("This stream won't play").assertIsDisplayed()
        compose.onNodeWithText("Kick is not sending a picture right now").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()

        assertEquals(listOf<WatchIntent>(WatchIntent.TryAgain), sent)
    }

    @Test
    fun theChannelPageOfAnEndedStreamComesLater() {
        show(watching(WatchView.ENDED))

        compose.onNodeWithText("The stream has ended").assertIsDisplayed()
        compose.onNodeWithText("Go to channel").assertIsNotEnabled().performClick()

        assertEquals(emptyList<WatchIntent>(), sent)
    }

    @Test
    fun theTurnButtonAsksForATurn() {
        show()
        press("Full screen")
        assertEquals(listOf(Way.SIDEWAYS), turns)
    }

    @Test
    fun sidewaysItAsksForTheWayBack() {
        show(size = SIDEWAYS)
        press("Exit full screen")
        assertEquals(listOf(Way.UPRIGHT), turns)
    }

    @Test
    fun controlsWhosePagesComeLaterDoNothing() {
        show(size = SIDEWAYS)

        listOf("Picture in picture", "Player settings", "Chat").forEach {
            compose.onNodeWithContentDescription(it).assertIsNotEnabled()
            press(it)
        }

        assertEquals(emptyList<WatchIntent>(), sent)
    }

    @Test
    fun theHeartComesLater() {
        show()

        compose.onNodeWithContentDescription("Follow").assertIsNotEnabled()
    }

    @Test
    fun theRunningTimeCountsOn() {
        show()
        compose.onNodeWithText("3:46:12").assertIsDisplayed()

        now += 1.seconds
        compose.mainClock.advanceTimeBy(1_000)

        compose.onNodeWithText("3:46:13").assertIsDisplayed()
    }

    @Test
    fun aShortWaitForThePictureShowsASpinnerWithoutWords() {
        show(watching(WatchView.PLAYING, controls = false, buffering = true))

        compose.onNodeWithContentDescription("Loading").assertIsDisplayed()
        compose.onAllNodesWithText("Reconnecting").assertCountEquals(0)
    }

    @Test
    fun thePictureIsAsWideAsThePhoneUnderTheStatusBar() {
        show()

        val bounds = picture().getUnclippedBoundsInRoot()
        assertEquals(50f, bounds.top.value, 1f)
        assertEquals(412f, (bounds.right - bounds.left).value, 1f)
        assertEquals(232f, (bounds.bottom - bounds.top).value, 1f)
    }

    @Test
    fun sidewaysItHasTheWholeScreen() {
        show(size = SIDEWAYS)

        val bounds = picture().getUnclippedBoundsInRoot()
        assertEquals(915f, (bounds.right - bounds.left).value, 1f)
        assertEquals(412f, (bounds.bottom - bounds.top).value, 1f)
    }

    @Test
    fun aScreenReaderReachesEveryControlFromTheTopDown() {
        show(watching(WatchView.PLAYING, behind = true))

        assertEquals(
            listOf(
                "Video",
                "Close stream",
                "Picture in picture",
                "Player settings",
                "Pause",
                "3:46:12",
                "Back to live",
                "Full screen",
                "Mossback, Twitch, 4,200 viewers, Winter giveaway stream! !tactics !giveaway",
                "Follow",
            ),
            spoken(),
        )
    }

    @Test
    fun andSideways() {
        show(watching(WatchView.RECONNECTING), SIDEWAYS)

        assertEquals(
            listOf(
                "Video",
                "Close stream",
                "Mossback, Twitch, 4,200 viewers, Winter giveaway stream! !tactics !giveaway",
                "Picture in picture",
                "Player settings",
                "Loading",
                "Reconnecting",
                "Reload",
                "3:46:12",
                "Chat",
                "Exit full screen",
            ),
            spoken(),
        )
    }

    @Test
    fun withAScreenReaderThePictureCanBeAskedForItsControls() {
        show(watching(WatchView.PLAYING, controls = false))

        compose
            .onNodeWithContentDescription("Video")
            .assertContentDescriptionContains("Video")
            .performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf<WatchIntent>(WatchIntent.Tap), sent)
    }

    /** What is read out, in the order given to a screen reader: groups first, then the order asked for in each. */
    private fun spoken(): List<String> = compose.onRoot().fetchSemanticsNode().inOrder()

    private fun SemanticsNode.inOrder(): List<String> {
        val own =
            config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                ?: config.getOrNull(SemanticsProperties.Text)?.joinToString()
        val inside =
            children
                .sortedBy { it.config.getOrNull(SemanticsProperties.TraversalIndex) ?: 0f }
                .flatMap { it.inOrder() }
        return listOfNotNull(own) + inside
    }

    private fun assertPreview(shown: Boolean) =
        compose.onAllNodesWithTag(WatchTags.PREVIEW).assertCountEquals(if (shown) 1 else 0)

    @Test
    fun thePreviewIsThereUntilTheFirstPicture() {
        hasPicture = false
        show(watching(WatchView.STARTING))
        assertPreview(true)

        state = watching(WatchView.PLAYING)
        settle()
        assertPreview(true)

        hasPicture = true
        settle()
        assertPreview(false)
    }

    @Test
    fun aStreamThatWontPlayOrIsOverShowsThePreviewAgain() {
        show(watching(WatchView.WONT_PLAY))
        assertPreview(true)

        state = watching(WatchView.ENDED)
        settle()
        assertPreview(true)
    }

    @Test
    fun reconnectingAndPausingKeepTheLastPicture() {
        show(watching(WatchView.RECONNECTING))
        assertPreview(false)

        state = watching(WatchView.PAUSED)
        settle()
        assertPreview(false)
    }

    @Test
    fun aStreamWithoutAPreviewStartsOnBlack() {
        hasPicture = false
        val starting = watching(WatchView.STARTING)
        show(starting.copy(stream = starting.stream?.copy(thumbnailUrl = null)))

        assertPreview(false)
        compose.onNodeWithTag(WatchTags.BLANK).assertExists()
    }

    @Test
    fun theControlsComeFastAndGoSlowly() {
        show(watching(WatchView.PLAYING, controls = false))

        change(watching(WatchView.PLAYING))
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithContentDescription("Pause").assertExists()
        settle()

        change(watching(WatchView.PLAYING, controls = false))
        compose.mainClock.advanceTimeBy(224)
        compose.onNodeWithContentDescription("Pause").assertExists()
        compose.mainClock.advanceTimeBy(80)
        compose.onAllNodesWithContentDescription("Pause").assertCountEquals(0)
    }

    private fun change(next: WatchUiState) {
        compose.runOnUiThread { state = next }
        compose.waitForIdle()
    }

    @Test
    fun aButtonGivesWayUnderAFinger() {
        show()
        val pause = compose.onNodeWithContentDescription("Pause")
        val width = pause.fetchSemanticsNode().boundsInRoot.width

        pause.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(300)

        assertEquals(Press.BUTTON, pause.fetchSemanticsNode().boundsInRoot.width / width, 0.01f)
    }
}
