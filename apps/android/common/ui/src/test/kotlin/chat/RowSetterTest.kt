package io.github.kemurixd.lurk.android.common.ui.chat

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.Look
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.feature.chat.ChatBadge
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatReply
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 35], application = Application::class)
class RowSetterTest {
    private val usual = ChatStyle(density = 1f, gap = 14, cardStrength = 0.22f)

    private fun set(
        row: ChatRow,
        style: ChatStyle = usual,
        width: Int = 262,
    ): SetRow = RowSetter(ApplicationProvider.getApplicationContext(), style, width).set(row)

    private val long = ChatPiece.Text("first time here, is this the last round of the cup?")

    @Test
    fun `loading the font for emoji really draws one`() {
        val drawn = RowSetter(ApplicationProvider.getApplicationContext(), usual, 262).loadEmoji()

        assertTrue((0 until drawn.width).any { x -> (0 until drawn.height).any { y -> drawn.getPixel(x, y) != 0 } })
    }

    @Test
    fun `a line of text is as high as drawn, and two have a little room between them`() {
        assertEquals(21, set(message(1)).height)
        assertEquals(21 + 2 + 21, set(message(1, long)).height)
    }

    @Test
    fun `an emote makes its line higher and sits in the middle of it`() {
        val row = set(message(1, ChatPiece.Text("top corner "), emote()))

        assertEquals(28, row.height)
        val place = row.pictures.single().place
        assertEquals(listOf(0, 28, 28), listOf(place.top, place.width(), place.height()))
    }

    @Test
    fun `one that is very wide gets lower, and a small one stays small`() {
        val wide = set(message(1, emote(width = 128, height = 32))).pictures.single().key
        val small = set(message(1, emote(width = 20, height = 14))).pictures.single().key

        assertEquals(84 to 21, wide.width to wide.height)
        assertEquals(20 to 14, small.width to small.height)
    }

    @Test
    fun `it takes the smallest file that is sharp enough`() {
        fun file(density: Float) =
            set(message(1, emote()), usual.copy(density = density), width = 1_000)
                .pictures
                .single()
                .key
                .url
                .substringAfterLast('/')

        assertEquals("1x.webp", file(1f))
        assertEquals("2x.webp", file(2f))
        assertEquals("4x.webp", file(3.5f))
        assertEquals("4x.webp", file(6f))
    }

    @Test
    fun `overlays lie on the middle of their emote`() {
        val row = set(message(1, emote(width = 64).copy(overlays = listOf(emote("hat")))))

        val (below, above) = row.pictures
        assertEquals(below.place.centerX(), above.place.centerX())
        assertEquals(below.place.centerY(), above.place.centerY())
    }

    @Test
    fun `flagged ones are blurred and flashing ones still, unless the viewer wants otherwise`() {
        fun look(
            emote: ChatPiece.Emote,
            style: ChatStyle = usual,
        ) = set(message(1, emote), style)
            .pictures
            .single()
            .key
            .look

        assertEquals(Look.MOVING, look(emote()))
        assertEquals(Look.BLURRED, look(emote().copy(flagged = true)))
        assertEquals(Look.MOVING, look(emote().copy(flagged = true), usual.copy(blurSensitive = false)))
        assertEquals(Look.MOVING, look(emote().copy(unlisted = true)))
        assertEquals(Look.BLURRED, look(emote().copy(unlisted = true), usual.copy(blurUnlisted = true)))
        assertEquals(Look.STILL, look(emote().copy(flashing = true)))
        assertEquals(Look.STILL, look(emote(), usual.copy(moves = false)))
    }

    @Test
    fun `a badge without a picture takes no room`() {
        val bare = message(1).copy(author = Pinto.copy(badges = listOf(ChatBadge("og", null, null))))

        assertEquals(0, set(bare).pictures.size)
    }

    @Test
    fun `a highlight is a card with its words above the message`() {
        val first = message(1).copy(highlight = HighlightType.FIRST_MESSAGE, heading = "First message")
        // Its two paddings, the head, the gap and the line.
        assertEquals(12 + 18 + 8 + 21 + 12, set(first).height)

        val raid = first.copy(pieces = emptyList(), author = null, heading = "maple_ is raiding with 240 viewers")
        assertEquals(12 + 2 * 18 + 2 + 12, set(raid).height)
    }

    @Test
    fun `what is answered stands above in one line`() {
        val reply =
            message(
                1,
            ).copy(reply = ChatReply("softserve", "yes, winner takes it, and then there is a lot more"))

        assertEquals(17 + 3 + 21, set(reply).height)
    }

    @Test
    fun `a deleted one says so`() {
        val row = set(message(1).copy(pieces = emptyList(), deleted = true))

        assertEquals("pinto: Message deleted", row.description)
        assertEquals(21, row.height)
    }

    @Test
    fun `a line about the chat has only its words`() {
        val row = set(ChatRow("1", ChatRowKind.LINE, null, null, emptyList(), heading = "Chat was cleared"))

        assertEquals("Chat was cleared", row.description)
        assertEquals(18, row.height)
    }

    @Test
    fun `everything grows with the text`() {
        val row = set(message(1, emote()), usual.copy(textSize = ChatSize.LARGE))

        assertEquals(37, row.height)
        assertEquals(
            37,
            row.pictures
                .single()
                .place
                .height(),
        )
    }

    @Test
    fun `it reads out emotes by their name`() {
        val row = set(message(1, ChatPiece.Text("hi "), emote("catJAM"), ChatPiece.Mention("@bram", "bram", true)))

        assertTrue(row.description, row.description == "pinto: hi catJAM@bram")
    }
}
