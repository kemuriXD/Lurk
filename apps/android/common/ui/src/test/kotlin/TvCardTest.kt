package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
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

    /** 106 of picture, 9 between and 36 of text, always. */
    private fun assertTheCardKeepsItsShape(hasCategory: Boolean = true) {
        compose.onNodeWithTag("card").assertWidthIsEqualTo(188.dp).assertHeightIsEqualTo(151.dp)
        val card = compose.onNodeWithTag("card").getBoundsInRoot()
        val lines = listOf(TvCardTags.NAME to 115.dp, TvCardTags.CATEGORY to 134.dp)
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
}
