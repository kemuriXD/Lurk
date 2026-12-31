package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class StreamRowTest {
    @get:Rule
    val compose = createComposeRule()

    private var opened = 0

    private fun show(stream: Stream) {
        compose.setContent {
            LurkTheme { StreamRow(stream, onClick = { opened++ }, Modifier.width(372.dp).testTag("row")) }
        }
    }

    private fun assertTheRowKeepsItsShape() {
        compose.onNodeWithTag("row").assertHeightIsEqualTo(74.dp)
        val picture = compose.onNodeWithTag(StreamRowTags.PICTURE, useUnmergedTree = true).getBoundsInRoot()
        val row = compose.onNodeWithTag("row").getBoundsInRoot()
        listOf(StreamRowTags.NAME, StreamRowTags.TITLE, StreamRowTags.DETAILS).forEach { tag ->
            val text = compose.onNodeWithTag(tag, useUnmergedTree = true).getBoundsInRoot()
            assertTrue("$tag overlaps the picture", text.left >= picture.right)
            assertTrue(
                "$tag leaves the row",
                text.right <= row.right && text.top >= row.top && text.bottom <= row.bottom,
            )
        }
    }

    @Test
    fun aRowWithNoPictureKeepsItsShape() {
        show(testStream(Platform.TWITCH))

        assertTheRowKeepsItsShape()
    }

    @Test
    fun aTitleFullOfEmojiStaysOnOneLine() {
        show(testStream(Platform.TWITCH, title = "\uD83D\uDD25".repeat(200)))

        assertTheRowKeepsItsShape()
    }

    @Test
    fun aRightToLeftNameAndAVeryLongOneStayInPlace() {
        show(
            testStream(
                Platform.KICK,
                displayName = "محمد ".repeat(20),
                category = Category(Platform.KICK, "1", "لعبة", boxArtUrl = null),
            ),
        )

        assertTheRowKeepsItsShape()
    }

    /** Where such a text is cut its last letter gets another shape, and the line can come out wider than asked for. */
    @Test
    fun theFirstLetterOfALongArabicTitleIsWhole() {
        var width by mutableStateOf(372.dp)
        val stream = testStream(Platform.KICK, title = "مكملين معكم لنهاية العام مع أقوى الجيمات والتحديات")
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                LurkTheme { StreamRow(stream, onClick = {}, Modifier.width(width).background(Color.Black)) }
            }
        }

        (330..372 step 3).forEach {
            width = it.dp
            compose.waitForIdle()
            val title = compose.onNodeWithTag(StreamRowTags.TITLE, useUnmergedTree = true).captureToImage().toPixelMap()
            val inkAtTheEdge = (0 until title.height).count { y -> title[title.width - 1, y].luminance() > 0.2f }
            assertEquals("cut at a width of $width", 0, inkAtTheEdge)
        }
    }

    @Test
    fun nobodyWatchingStillFits() {
        show(testStream(Platform.KICK, viewers = 0))

        assertTheRowKeepsItsShape()
    }

    @Test
    fun itIsReadAsOneSentence() {
        show(
            testStream(
                Platform.KICK,
                displayName = "PawnStorm",
                viewers = 8_400,
                title = "Three wins then a special",
                category = Category(Platform.KICK, "1", "Chess", boxArtUrl = null),
            ),
        )

        val said =
            compose
                .onNodeWithTag("row")
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.ContentDescription)
        assertEquals(listOf("PawnStorm, Kick, Chess, 8,400 viewers, Three wins then a special"), said)
    }

    @Test
    fun withoutACategoryNothingStandsInItsPlace() {
        show(testStream(Platform.TWITCH, displayName = "Mossback", viewers = 1, title = "Hello"))

        val said =
            compose
                .onNodeWithTag("row")
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.ContentDescription)
        assertEquals(listOf("Mossback, Twitch, 1 viewer, Hello"), said)
    }

    @Test
    fun aPressOpensIt() {
        show(testStream(Platform.TWITCH))

        compose.onNodeWithTag("row").performClick()

        assertEquals(1, opened)
    }
}
