package io.github.kemurixd.lurk.android.tv.watch

import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.ChatSpot
import io.github.kemurixd.lurk.core.model.ChatWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where chat is on a page of 960 by 540. */
class ChatFrameTest {
    private val usual = ChatSettings()
    private val docked = ChatSettings(docked = true)

    @Test
    fun itStartsOnTheRight() = assertEquals(ChatFrame(638f, 32f, 298f, 476f), usual.frame())

    @Test
    fun everyPlaceIsAsDrawn() {
        fun at(
            place: ChatPlace,
            messages: Int,
        ) = usual.copy(place = place, messages = messages).frame()
        assertEquals(ChatFrame(24f, 32f, 298f, 476f), at(ChatPlace.LEFT, 10))
        assertEquals(ChatFrame(638f, 24f, 298f, 266f), at(ChatPlace.TOP_RIGHT, 5))
        assertEquals(ChatFrame(638f, 250f, 298f, 266f), at(ChatPlace.BOTTOM_RIGHT, 5))
        assertEquals(ChatFrame(24f, 24f, 298f, 266f), at(ChatPlace.TOP_LEFT, 5))
        assertEquals(ChatFrame(24f, 250f, 298f, 266f), at(ChatPlace.BOTTOM_LEFT, 5))
        assertEquals(ChatFrame(24f, 334f, 560f, 182f), at(ChatPlace.BOTTOM, 3))
    }

    @Test
    fun aSideBoxGrowsUpwardsFromWhereItEnds() {
        assertEquals(508f, usual.copy(messages = 3).frame().bottom, 0.1f)
        ChatSize.entries.forEach { size ->
            val frame = usual.copy(textSize = size, messages = 11).frame()
            assertTrue("$size: $frame", frame.y >= 24f && frame.bottom <= 516f)
        }
    }

    @Test
    fun largerTextLeavesRoomForFewerMessages() {
        val most = ChatSize.entries.associateWith { ChatSettings(textSize = it, messages = 11).messagesShown }
        assertEquals(listOf(11, 11, 10, 7, 6), most.values.toList())
        assertEquals(4, ChatSettings(textSize = ChatSize.LARGEST, messages = 4).messagesShown)
    }

    @Test
    fun widthsChangeTheSideThatIsFree() {
        assertEquals(ChatFrame(536f, 32f, 400f, 476f), usual.copy(width = ChatWidth.WIDE).frame())
        assertEquals(ChatFrame(698f, 32f, 238f, 476f), usual.copy(width = ChatWidth.NARROW).frame())
        assertEquals(24f, usual.copy(width = ChatWidth.WIDE, place = ChatPlace.LEFT).frame().x, 0.1f)
    }

    @Test
    fun aFreeBoxStaysWithinTheMargins() {
        fun at(
            x: Float,
            y: Float,
        ) = usual.copy(place = ChatPlace.FREE, spot = ChatSpot(x, y), messages = 5).frame()
        assertEquals(ChatFrame(24f, 24f, 298f, 266f), at(0f, 0f))
        assertEquals(ChatFrame(638f, 250f, 298f, 266f), at(1f, 1f))
        assertEquals(ChatFrame(331f, 137f, 298f, 266f), at(0.5f, 0.5f))
    }

    @Test
    fun placingItBeginsWhereItIs() {
        val corner = usual.copy(place = ChatPlace.TOP_LEFT, messages = 5)
        assertEquals(ChatSpot(0f, 0f), corner.spotNow())
        val right = usual.copy(place = ChatPlace.FREE, spot = usual.spotNow())
        assertEquals(usual.frame(), right.frame())
    }

    @Test
    fun aDockedChatTakesTheHeightAndThePictureTheRest() {
        assertEquals(ChatFrame(636f, 0f, 324f, 540f), docked.frame())
        assertEquals(ChatFrame(0f, 91.125f, 636f, 357.75f), docked.picture())
        assertEquals(ChatFrame(696f, 0f, 264f, 540f), docked.copy(dockedWidth = ChatWidth.NARROW).frame())
        assertEquals(540f, docked.copy(dockedWidth = ChatWidth.WIDE).picture()?.width)
    }

    @Test
    fun anyOtherChatLeavesThePictureAlone() {
        assertNull(usual.picture())
        assertNull(docked.copy(dockedOver = true).picture())
    }

    @Test
    fun settingsOpenOnTheOtherSide() {
        assertFalse(usual.isOnLeft)
        assertFalse(docked.copy(place = ChatPlace.LEFT).isOnLeft)
        assertTrue(usual.copy(place = ChatPlace.BOTTOM).isOnLeft)
        assertTrue(usual.copy(place = ChatPlace.FREE, spot = ChatSpot(0.2f, 1f)).isOnLeft)
    }

    @Test
    fun theControlsMakeWayForChat() {
        fun around(
            place: ChatPlace,
            messages: Int = 5,
            width: ChatWidth = ChatWidth.MEDIUM,
        ) = usual.copy(place = place, messages = messages, width = width).around(controls = 480f)
        assertEquals(Around(), around(ChatPlace.RIGHT, 10))
        assertEquals(Around(controls = 346f, channel = 346f), around(ChatPlace.LEFT, 10))
        assertEquals(Around(channel = 346f), around(ChatPlace.TOP_LEFT))
        assertEquals(Around(controls = 346f), around(ChatPlace.BOTTOM_LEFT))
        assertEquals("beside it there is no room", Around(chatUp = 66f), around(ChatPlace.BOTTOM, 3))
        assertEquals(Around(), docked.around(480f))
    }

    @Test
    fun aChatThatCannotMakeWayIsNotThere() =
        assertTrue(usual.copy(place = ChatPlace.LEFT, width = ChatWidth.WIDE).around(controls = 640f).hidesChat)
}
