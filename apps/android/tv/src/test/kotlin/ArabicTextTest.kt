package io.github.kemurixd.lurk.android.tv

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.tv.watch.TvWatch
import io.github.kemurixd.lurk.android.tv.watch.watched
import io.github.kemurixd.lurk.android.tv.watch.watching
import io.github.kemurixd.lurk.core.model.Category
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val WORDS = "مكملين معكم لنهاية العام مع أقوى الجيمات والتحديات"

/** Long lines, each beginning with another letter, so that each is cut somewhere else. */
private val Lines = WORDS.indices.take(18).map { "${WORDS.drop(it).trim()} $WORDS $WORDS" }

/**
 * Where a long Arabic text is cut its last letter gets another shape, and the line can come out wider than asked for.
 * Its first letter has to be whole nevertheless.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class ArabicTextTest {
    @get:Rule
    val compose = createComposeRule()

    private fun PixelMap.hasInkAtTheRightEdge(top: Int = 0) =
        (top until height).any { y -> this[width - 1, y].luminance() > 0.2f }

    /** The lines with this text that lose something at the right. All of them are looked at, however many there are. */
    private fun cut(
        text: String,
        atLeast: Int,
    ): List<String> {
        val found = compose.onAllNodesWithText(text, useUnmergedTree = true)
        val lines = found.fetchSemanticsNodes().indices
        assertEquals("found $lines", true, lines.count() >= atLeast)
        return lines.filter { found[it].captureToImage().toPixelMap().hasInkAtTheRightEdge() }.map { "line $it: $text" }
    }

    @Test
    fun inSpotlight() {
        val tv = TvScreen(compose)
        val stream = channel(0)

        fun page(text: String) =
            stream
                .copy(title = text, category = Category(stream.channel.platform, "1", text, boxArtUrl = null))
                .let { spotlight(listOf(row(text, listOf(it))), picked = it) }
        tv.openSpotlight(page(Lines.first()))

        val cut =
            Lines.flatMap {
                tv.showSpotlight(page(it))
                compose.waitForIdle()
                // The title and the category of the big channel, the row's name and the card's category.
                cut(it, atLeast = 4)
            }

        assertEquals(emptyList<String>(), cut)
    }

    @Test
    fun whileWatching() {
        var text by mutableStateOf(Lines.first())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val other = channel(1).copy(displayName = text)
            val tile = other.copy(category = other.category?.copy(name = text))
            LurkTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    TvWatch(
                        watching(
                            stream = watched().copy(title = text),
                            switching = true,
                            others = listOf(channel(2), tile),
                        ),
                        onIntent = {},
                        onLeave = {},
                        hasPicture = true,
                        now = { NOW },
                    )
                }
            }
        }

        val cut =
            Lines.flatMap {
                text = it
                compose.mainClock.advanceTimeBy(600)
                val channel = compose.onNodeWithContentDescription("Mossback", substring = true)
                val picture = channel.captureToImage().toPixelMap()
                val title = listOf("title: $it").filter { picture.hasInkAtTheRightEdge(top = picture.height * 2 / 3) }
                title + cut(it, atLeast = 2)
            }

        assertEquals(emptyList<String>(), cut)
    }
}
