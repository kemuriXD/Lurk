package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.video.rememberVideoPlace
import io.github.kemurixd.lurk.android.common.ui.video.videoHole
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.coroutines.CoroutineContext

private const val CARD = "card"
private const val FRAME = 16L

/** The way between a red card and the video of a page. The list is blue and the page green around its picture. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w800dp-h800dp-mdpi")
class PreviewFlightTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(compose)

    private var flight = PreviewFlight()
    private val places = PlacesOnScreen()
    private var card by mutableStateOf<Rect?>(Rect(100f, 400f, 260f, 490f))
    private var hasVideo by mutableStateOf(false)
    private var screen by mutableStateOf(DpSize(400.dp, 800.dp))
    private var lists = 0
    private var taps = 0
    private var pageTaps = 0

    private fun show() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LurkTheme {
                Box(Modifier.size(screen)) {
                    val place = rememberVideoPlace()
                    FlightLayer(flight, place, places, corner = 12.dp, hasVideo, video = {}, list = { List() }) {
                        if (flight.isOpen || flight.isFlying) {
                            Box(Modifier.fillMaxSize().background(Color.Green).clickable { pageTaps++ }) {
                                val isWide = screen.width > screen.height
                                val video = if (isWide) screen else DpSize(400.dp, 225.dp)
                                Box(Modifier.offset(y = if (isWide) 0.dp else 40.dp).size(video).videoHole(place))
                            }
                        }
                    }
                }
            }
        }
        frames(3)
    }

    @Composable
    private fun List() {
        SideEffect { lists++ }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Blue)
                .testTag("list")
                .clickable { taps++ },
        ) {
            card?.let {
                Box(
                    Modifier
                        .offset(it.left.dp, it.top.dp)
                        .size(it.width.dp, it.height.dp)
                        .placed(LocalPlaces.current, CARD)
                        .background(Color.Red),
                )
            }
        }
    }

    private fun frames(count: Int) =
        repeat(count) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }

    private fun open(from: Rect? = places.of(CARD)) {
        compose.runOnUiThread { flight.open(from, picture = null, channel = CARD) }
    }

    private fun close(expected: Rect? = null) {
        compose.runOnUiThread { flight.close(expected) { places.of(CARD) } }
    }

    private fun land() {
        repeat(40) { if (flight.isFlying) frames(1) }
        assertFalse(flight.isFlying)
        frames(1)
    }

    private fun preview(): Rect = compose.onNodeWithTag(FlightTags.PREVIEW).fetchSemanticsNode().boundsInRoot

    private fun hasPreview() = compose.onAllNodes(hasTestTag(FlightTags.PREVIEW)).fetchSemanticsNodes().isNotEmpty()

    private fun hasList() =
        compose
            .onAllNodes(hasTestTag("list"), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()

    private fun screenshot(): Bitmap {
        lateinit var shot: Bitmap
        compose.runOnUiThread {
            shot =
                compose.activity.window.decorView
                    .drawToBitmap()
        }
        return shot
    }

    private fun assertNear(
        expected: Rect,
        actual: Rect,
        within: Float = 1f,
    ) {
        val off =
            listOf(
                expected.left - actual.left,
                expected.top - actual.top,
                expected.right - actual.right,
                expected.bottom - actual.bottom,
            )
        assertTrue("$expected, not $actual", off.all { it in -within..within })
    }

    private val video = Rect(0f, 40f, 400f, 265f)

    @Test
    fun opensFromTheCardThatWasPressed() {
        show()
        val from = card!!
        open()
        frames(1)
        assertNear(from, preview())
        frames(6)
        val before = preview()
        assertTrue("$before", before.width > from.width && before.width < video.width)
        assertTrue("$before", before.top < from.top && before.top > video.top)
        frames(14)
        assertNear(video, preview(), within = 6f)
        land()
        assertEquals(1f, flight.progress, 0f)
    }

    @Test
    fun theWayTakesAThirdOfASecond() {
        show()
        open()
        val start = compose.mainClock.currentTime
        repeat(40) { if (flight.isFlying) frames(1) }
        assertTrue(
            "${compose.mainClock.currentTime - start}",
            compose.mainClock.currentTime - start in 320L..320L + 4 * FRAME,
        )
    }

    @Test
    fun aShorterFlightHasLandedSooner() {
        flight = PreviewFlight(millis = 240)
        show()
        open()
        val start = compose.mainClock.currentTime
        repeat(40) { if (flight.isFlying) frames(1) }
        assertTrue(
            "${compose.mainClock.currentTime - start}",
            compose.mainClock.currentTime - start in 240L..240L + 4 * FRAME,
        )
    }

    @Test
    fun backHalfwayTurnsRoundFromThere() {
        show()
        open()
        frames(12)
        val before = preview()
        val gone = flight.progress
        assertTrue("$gone", gone in 0.2f..0.8f)
        close()
        frames(1)
        // One frame further at most.
        assertNear(before, preview(), within = 45f)
        val start = compose.mainClock.currentTime
        land()
        // Only as long as the part of the way that was left.
        assertTrue(compose.mainClock.currentTime - start < 320 * gone + 6 * FRAME)
        assertEquals(0f, flight.progress, 0f)
        assertFalse(flight.isOpen)
    }

    @Test
    fun theSameChannelPressedOnItsWayBackTurnsRoundAsWell() {
        show()
        open()
        land()
        close()
        frames(10)
        val before = preview()
        open()
        frames(1)
        assertNear(before, preview(), within = 45f)
        land()
        assertTrue(flight.isOpen)
        assertEquals(1f, flight.progress, 0f)
    }

    @Test
    fun aCardThatHasGoneMeansAFade() {
        show()
        open()
        land()
        card = null
        close()
        frames(8)
        assertNear(video, preview())
        assertTrue("${flight.progress}", flight.progress in 0.01f..0.99f)
        land()
        assertEquals(0f, flight.progress, 0f)
    }

    @Test
    fun aCardThatMovesOnTheWayBackMeansAFadeFromThere() {
        show()
        open()
        land()
        close()
        frames(9)
        card = card!!.translate(0f, 90f)
        frames(3)
        val before = preview()
        val strength = flight.presence
        frames(3)
        assertNear(before, preview())
        assertTrue(flight.presence < strength)
        land()
    }

    /** The chosen card of a TV sinks when the focus goes on, and is still the same card. */
    @Test
    fun aCardThatOnlyShrinksIsFollowed() {
        show()
        open()
        land()
        close()
        frames(9)
        card = card!!.inflate(-8f)
        frames(8)
        assertEquals(1f, flight.presence, 0f)
        frames(5)
        if (flight.isFlying) assertNear(card!!, preview(), within = 12f)
    }

    @Test
    fun aSecondPressDuringTheFlightDoesNothing() {
        show()
        open()
        frames(5)
        val before = flight.progress
        val openings = flight.openings
        compose.runOnUiThread { flight.open(Rect(0f, 700f, 160f, 790f), "https://pictures.invalid/2.jpg", "another") }
        frames(1)
        assertTrue(flight.progress > before)
        assertEquals(CARD, flight.channel)
        assertEquals(openings, flight.openings)
    }

    @Test
    fun lessMotionFadesIn150() {
        val clock = BroadcastFrameClock()
        flight.open(Rect(100f, 400f, 260f, 490f), null, CARD)
        val job =
            CoroutineScope(Dispatchers.Unconfined + clock + StillMotion).launch {
                flight.fly(hasVideo = false) { true }
            }
        clock.sendFrame(0)
        clock.sendFrame(75_000_000)
        assertNear(video, flight.place(video))
        assertEquals(0.5f, flight.progress, 0.01f)
        clock.sendFrame(150_000_000)
        assertFalse(flight.isFlying)
        assertEquals(1f, flight.progress, 0f)
        job.cancel()
    }

    @Test
    fun noListIsDrawnOnceItHasLanded() {
        show()
        open()
        frames(5)
        assertTrue(lists > 0)
        assertTrue(hasPreview())
        land()
        assertFalse(hasPreview())
        assertFalse(hasList())
        // The page is all there is, with the hole in it.
        val shot = screenshot()
        assertEquals(Color.Green.toArgb(), shot.getPixel(200, 600))
        assertEquals(0, shot.getPixel(200, 150))
    }

    @Test
    fun turnedSidewaysItStillLands() {
        screen = DpSize(800.dp, 360.dp)
        card = Rect(100f, 200f, 260f, 290f)
        show()
        open()
        frames(22)
        // On the picture in the middle, not on the whole width.
        assertNear(Rect(80f, 0f, 720f, 360f), preview(), within = 12f)
        land()
        assertEquals(1f, flight.progress, 0f)
    }

    /** Behind the window, where a real video is, there is nothing here. */
    @Test
    fun leavingAVideoShowsItUntilThePreviewHasCoveredIt() {
        show()
        open()
        hasVideo = true
        land()
        close()
        frames(2)
        assertEquals(0, screenshot().getPixel(200, 150))
        frames(12)
        val middle = preview().center
        assertEquals(1f, flight.cover, 0f)
        assertEquals(255, screenshot().getPixel(middle.x.toInt(), middle.y.toInt()) ushr 24)
    }

    @Test
    fun aVideoWithoutACardFadesIntoTheList() {
        show()
        open()
        hasVideo = true
        land()
        card = null
        close()
        repeat(12) {
            frames(1)
            if (!flight.isFlying) return@repeat
            assertEquals(0f, flight.cover, 0f)
        }
        land()
        assertEquals(Color.Blue.toArgb(), screenshot().getPixel(200, 150))
    }

    @Test
    fun onTheWayBackThePageTakesNoTouchAndTheListDoes() {
        show()
        open()
        land()
        close()
        frames(3)
        compose.onNodeWithTag("list").performTouchInput {
            down(center.copy(y = 700f))
            up()
        }
        frames(1)
        assertEquals(0, pageTaps)
        assertEquals(1, taps)
    }

    /** A slow device has its list only later. */
    @Test
    fun withAnExpectedCardItSetsOffBeforeThereIsAList() {
        show()
        val from = card!!
        open()
        land()
        card = null
        close(expected = from)
        frames(6)
        assertTrue(preview().width < video.width - 5)
        card = from
        frames(12)
        assertEquals(1f, flight.presence, 0f)
        assertNear(from, preview(), within = 25f)
        land()
    }

    @Test
    fun aCardThatIsNotWhereItWasExpectedMeansAFadeFromThere() {
        show()
        val from = card!!
        open()
        land()
        card = null
        close(expected = from)
        frames(6)
        card = from.translate(0f, 90f)
        frames(3)
        val before = preview()
        frames(3)
        assertNear(before, preview())
        assertTrue(flight.presence < 1f)
        land()
    }

    @Test
    fun anExpectedCardThatNeverComesMeansAFade() {
        show()
        val from = card!!
        open()
        land()
        card = null
        close(expected = from)
        frames(17)
        assertTrue(flight.presence < 1f)
        assertTrue(preview().width > from.width + 20)
        land()
        assertEquals(0f, flight.progress, 0f)
    }

    @Test
    fun aLongFrameMakesItLateButNotLeap() {
        val clock = BroadcastFrameClock()
        flight.open(Rect(100f, 400f, 260f, 490f), null, CARD)
        val job = CoroutineScope(Dispatchers.Unconfined + clock).launch { flight.fly(hasVideo = false) { true } }
        clock.sendFrame(0)
        clock.sendFrame(200_000_000)
        assertTrue("${flight.progress}", flight.progress in 0.01f..0.05f)
        job.cancel()
    }

    @Test
    fun aListIsTakenAwayInPiecesWithoutBeingDrawn() {
        flight = PreviewFlight(pieces = 4)
        show()
        open()
        repeat(40) { if (flight.isFlying) frames(1) }
        frames(1)
        assertTrue(flight.cleared in 0..2)
        compose.onNodeWithTag("list", useUnmergedTree = true).assertIsNotDisplayed()
        assertEquals(Color.Green.toArgb(), screenshot().getPixel(200, 600))
        frames(5)
        assertEquals(4, flight.cleared)
        val built = lists
        close()
        frames(2)
        assertEquals("the list is a new one", built + 1, lists)
    }

    /** What is drawn may be a frame behind what has ended. */
    @Test
    fun nothingFlashesInTheFrameItLandsIn() {
        val clock = BroadcastFrameClock()
        listOf(Rect(100f, 400f, 260f, 490f), null).forEach { card ->
            flight.land(open = true)
            flight.close { card }
            val job = CoroutineScope(Dispatchers.Unconfined + clock).launch { flight.fly(hasVideo = false) { true } }
            var at = 0L
            repeat(60) { if (flight.isFlying) clock.sendFrame(FRAME * 1_000_000 * at++) }
            assertFalse(flight.isFlying)
            assertEquals(0f, flight.progress, 0f)
            if (card == null) assertEquals(0f, flight.presence, 0f) else assertNear(card, flight.place(video))
            job.cancel()
        }
    }

    /**
     * Only a page that is there as a whole shows the video, and that is black until its first picture. The last step
     * before that is already drawn as a whole, so the frames here come close enough to each other to meet it.
     */
    @Test
    fun thePageHasItsPreviewAsSoonAsItIsWhole() {
        val clock = BroadcastFrameClock()
        // As in the app, where what follows a frame may only come after that frame has been drawn.
        val later = ArrayDeque<Runnable>()
        val afterwards =
            object : CoroutineDispatcher() {
                override fun dispatch(
                    context: CoroutineContext,
                    block: Runnable,
                ) {
                    later += block
                }
            }
        flight.open(Rect(100f, 400f, 260f, 490f), "picture", "channel")
        val job = CoroutineScope(afterwards + clock).launch { flight.fly(hasVideo = false) { true } }
        var at = 0L
        var whole = 0
        while (flight.isFlying) {
            while (later.isNotEmpty()) later.removeFirst().run()
            clock.sendFrame(1_000_000 * at++)
            if (flight.page > 254 / 255f) assertFalse("${flight.page}", flight.isBetween)
            if (flight.page < 0.95f) assertTrue("${flight.page}", flight.isBetween)
            if (flight.page == 1f) whole++
        }
        assertTrue(whole > 0)
        job.cancel()
    }
}
