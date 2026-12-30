package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.testing.testStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
class TvCardTest {
    @get:Rule
    val compose = createComposeRule()

    private var now by mutableLongStateOf(0)

    private fun show(stream: Stream) {
        compose.setContent { LurkTheme { TvCard(stream, { false }, { now }, Modifier.testTag("card")) } }
    }

    private fun part(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)

    /** 144 of picture, 9 between and 36 of text, always. */
    private fun assertTheCardKeepsItsShape(hasCategory: Boolean = true) {
        compose.onNodeWithTag("card").assertWidthIsEqualTo(256.dp).assertHeightIsEqualTo(189.dp)
        val card = compose.onNodeWithTag("card").getBoundsInRoot()
        val lines = listOf(TvCardTags.NAME to 153.dp, TvCardTags.CATEGORY to 172.dp)
        lines.take(if (hasCategory) 2 else 1).forEach { (tag, top) ->
            val text = part(tag).getBoundsInRoot()
            assertEquals(tag, top, text.top)
            assertTrue("$tag leaves the card", text.right <= card.right)
        }
    }

    @Test
    fun withoutPictureCategoryOrStartItKeepsItsShape() {
        show(testStream(Platform.TWITCH))
        assertTheCardKeepsItsShape(hasCategory = false)
        part(TvCardTags.TIME).assertDoesNotExist()
    }

    @Test
    fun longNamesKeepTheirBadgeAndEndInDots() {
        val long = "a very long name that could never fit on one card"
        show(testStream(Platform.KICK, displayName = long, category = Category(Platform.KICK, "1", long, null)))
        assertTheCardKeepsItsShape()
    }

    @Test
    fun tallScriptsAndEmojiKeepTheirLines() {
        val name = "قناة الألعاب 🎮🏆"
        show(testStream(Platform.TWITCH, displayName = name, category = Category(Platform.TWITCH, "1", name, null)))
        assertTheCardKeepsItsShape()
    }

    /** Where such a text is cut its last letter gets another shape, and the line can come out wider than asked for. */
    @Test
    fun theFirstLetterOfALongArabicNameIsWhole() {
        val words = "مكملين معكم لنهاية العام مع أقوى الجيمات والتحديات"
        // One line at a time, because tall letters of one reach into the other.
        var name by mutableStateOf("")
        var category by mutableStateOf("")
        compose.setContent {
            val shown = Category(Platform.KICK, "1", category, boxArtUrl = null)
            val stream = testStream(Platform.KICK, displayName = name, category = shown)
            LurkTheme { TvCard(stream, { false }, { now }, Modifier.background(Color.Black)) }
        }

        fun isCut(text: String): Boolean {
            compose.waitForIdle()
            return compose.onNodeWithText(text, useUnmergedTree = true).hasInkAtTheRightEdge()
        }

        val cut =
            words.indices.take(18).flatMap { from ->
                val text = "${words.drop(from).trim()} $words"
                name = text
                category = ""
                val names = listOf("name $from").filter { isCut(text) }
                name = ""
                category = text
                names + listOf("category $from").filter { isCut(text) }
            }
        assertEquals(emptyList<String>(), cut)
    }

    private fun SemanticsNodeInteraction.hasInkAtTheRightEdge(): Boolean {
        val line = captureToImage().toPixelMap()
        return (0 until line.height).any { y -> line[line.width - 1, y].luminance() > 0.2f }
    }

    @Test
    fun theRunningTimeGoesOn() {
        now = 13_500_000
        show(testStream(Platform.TWITCH, startedAt = Instant.fromEpochMilliseconds(0)))
        part(TvCardTags.TIME).onChildren().onFirst().assertTextEquals("3:45")
        now += 60_000
        compose.waitForIdle()
        part(TvCardTags.TIME).onChildren().onFirst().assertTextEquals("3:46")
    }

    @Test
    fun aScreenReaderHearsTheWholeChannel() {
        show(testStream(Platform.TWITCH, displayName = "Mossback", viewers = 8_400, title = "Full run"))
        compose.onNodeWithContentDescription("Mossback, Twitch, 8,400 viewers, Full run").assertExists()
    }

    private var chosen by mutableIntStateOf(0)

    private fun showTwo() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LurkTheme {
                Row(Modifier.background(Color.Black).padding(40.dp), Arrangement.spacedBy(16.dp)) {
                    repeat(2) { TvCard(testStream(Platform.TWITCH), { chosen == it }, { 0 }) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(300)
    }

    private fun choose(card: Int) {
        compose.runOnUiThread { chosen = card }
        compose.waitForIdle()
    }

    private fun bounds(
        tag: String,
        card: Int,
    ) = compose
        .onAllNodesWithTag(tag, useUnmergedTree = true)[card]
        .fetchSemanticsNode()
        .boundsInRoot
        .let { with(compose.density) { DpRect(it.left.toDp(), it.top.toDp(), it.right.toDp(), it.bottom.toDp()) } }

    private fun share(card: Int): Float = bounds(TvCardTags.PICTURE, card).width / 256.dp

    /** How white the line under a card's picture is, in the middle. */
    private fun outline(card: Int): Float {
        val picture = bounds(TvCardTags.PICTURE, card)
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        return with(compose.density) {
            image
                .getColor(
                    ((picture.left + picture.right) / 2).roundToPx(),
                    (picture.bottom + 1.6.dp).roundToPx(),
                ).red()
        }
    }

    @Test
    fun theChosenCardGrowsWhileTheLastOneSinks() {
        showTwo()
        assertEquals("chosen from the start", 1.08f, share(0), 0.001f)
        assertEquals(1f, share(1), 0.001f)

        choose(1)
        compose.mainClock.advanceTimeBy(96)
        assertTrue("${share(0)} and ${share(1)}", share(0) in 1.005f..1.075f && share(1) in 1.005f..1.075f)

        compose.mainClock.advanceTimeBy(180 - 96 + 48)
        assertEquals(1f, share(0), 0.001f)
        assertEquals(1.08f, share(1), 0.001f)
    }

    @Test
    fun theOutlineFadesIn() {
        showTwo()
        assertEquals(1f, outline(0), 0.02f)
        choose(1)
        compose.mainClock.advanceTimeBy(80)
        assertTrue("${outline(1)}", outline(1) in 0.1f..0.95f)
        compose.mainClock.advanceTimeBy(120 - 80 + 48)
        assertEquals(1f, outline(1), 0.02f)
        compose.mainClock.advanceTimeBy(200)
        assertEquals(0f, outline(0), 0.02f)
    }

    /** They keep their size, and stay as far from the picture's edges as they were. */
    @Test
    fun theNamesGoWithThePicture() {
        showTwo()
        val quiet = bounds(TvCardTags.NAME, 1)
        choose(1)
        compose.mainClock.advanceTimeBy(300)
        val grown = bounds(TvCardTags.NAME, 1)
        assertEquals(-10.24f, (grown.left - quiet.left).value, 0.3f)
        assertEquals(5.76f, (grown.top - quiet.top).value, 0.3f)
        assertEquals(quiet.height.value, grown.height.value, 0.1f)
    }

    @Test
    fun drawsNothingNewWhileItGrows() {
        showTwo()
        choose(1)
        compose.mainClock.advanceTimeByFrame()
        val before = Recomposer.runningRecomposers.value.map { it.changeCount }
        val start = share(1)
        repeat(12) { compose.mainClock.advanceTimeByFrame() }
        assertTrue("it has grown", share(1) > start)
        assertEquals(before, Recomposer.runningRecomposers.value.map { it.changeCount })
    }
}

/** With less motion nothing grows. The outline and a little light say which card it is. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
class TvCardStillTest {
    @get:Rule
    val compose = createComposeRule(StillMotion)

    private var isChosen by mutableStateOf(false)

    private fun light(): Float =
        compose.onRoot().captureToImage().asAndroidBitmap().let {
            with(compose.density) { it.getColor(168.dp.roundToPx(), 100.dp.roundToPx()).red() }
        }

    @Test
    fun withLessMotionTheChosenCardIsOnlyBrighter() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LurkTheme {
                Box(Modifier.background(Color.Black).padding(40.dp)) {
                    TvCard(testStream(Platform.TWITCH), { isChosen }, { 0 })
                }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        val before = light()

        compose.runOnUiThread { isChosen = true }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        val onItsWay = light()
        compose.mainClock.advanceTimeBy(200)

        assertTrue("$before, $onItsWay, ${light()}", before < onItsWay && onItsWay < light())
        compose.onNodeWithTag(TvCardTags.PICTURE, useUnmergedTree = true).assertWidthIsEqualTo(256.dp)
        val bounds = compose.onNodeWithTag(TvCardTags.PICTURE, useUnmergedTree = true).getBoundsInRoot()
        assertEquals(40.dp, bounds.left)
    }
}
