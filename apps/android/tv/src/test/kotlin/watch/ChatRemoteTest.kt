package io.github.kemurixd.lurk.android.tv.watch

import androidx.compose.runtime.mutableStateOf
import io.github.kemurixd.lurk.android.tv.TvMove
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.ChatWidth
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the remote does in the settings of chat. */
class ChatRemoteTest {
    private val settings = mutableStateOf(ChatSettings())
    private val asked = mutableListOf<ChatIntent>()
    private val now get() = settings.value
    private val remote =
        ChatRemote(settings) {
            asked += it
            settings.value = now.after(it)
        }

    private fun down(times: Int) = repeat(times) { remote.move(TvMove.DOWN) }

    private fun press() = remote.press(checkNotNull(remote.focused))

    private fun press(what: ChatChoice.What) =
        remote.press(remote.lines.flatten().first { it is ChatChoice.Open && it.what == what })

    private fun places() = remote.lines.flatten().map { (it as? ChatChoice.Open)?.what ?: it }

    @Test
    fun aFloatingBoxHasItsRows() {
        remote.open()
        val rows = ChatChoice.What.entries - ChatChoice.What.BY_HAND
        assertEquals(rows, places())
    }

    @Test
    fun aDockedChatHasOthers() {
        settings.value = ChatSettings(docked = true)
        remote.open()
        val beside =
            listOf(
                ChatChoice.What.POSITION,
                ChatChoice.OverVideo,
                ChatChoice.What.WIDTH,
                ChatChoice.What.TEXT_SIZE,
                ChatChoice.What.HIGHLIGHTS,
            )
        assertEquals(beside, places())

        down(1)
        press()
        assertTrue(now.dockedOver)
        assertEquals("the focus stays", ChatChoice.OverVideo, remote.focused)
        assertEquals(beside.toMutableList().apply { add(3, ChatChoice.What.BACKGROUND) }, places())
    }

    @Test
    fun positionOpensAtTheOneThatApplies() {
        remote.open()
        press()
        assertEquals(ChatPage.POSITION, remote.page)
        assertEquals(ChatChoice.At(ChatPlace.RIGHT), remote.focused)

        down(3)
        press()
        assertEquals(ChatPlace.BOTTOM_RIGHT, now.place)
        assertEquals("a small one", 5, now.messages)
        assertEquals("the page stays", ChatPage.POSITION, remote.page)

        down(3)
        press()
        assertEquals(ChatPlace.BOTTOM to 3, now.place to now.messages)
        remote.move(TvMove.UP)
        remote.focus(ChatChoice.Dock)
        press()
        assertTrue(now.docked)
    }

    @Test
    fun theHeightIsKeptBetweenPlacesOfOneKind() {
        settings.value = ChatSettings(messages = 7)
        remote.press(ChatChoice.At(ChatPlace.LEFT))
        assertEquals(ChatPlace.LEFT to 7, now.place to now.messages)
    }

    @Test
    fun backGoesPageByPage() {
        remote.open()
        press()
        assertTrue(remote.goBack())
        assertEquals(ChatPage.SETTINGS, remote.page)
        assertTrue(remote.goBack())
        assertNull(remote.page)
        assertFalse(remote.goBack())
    }

    @Test
    fun theListEndsAtBothEnds() {
        remote.open()
        remote.move(TvMove.UP)
        assertEquals(remote.lines.first().first(), remote.focused)
        down(20)
        assertEquals(remote.lines.last().last(), remote.focused)
        remote.move(TvMove.RIGHT)
        assertEquals(remote.lines.last().last(), remote.focused)
    }

    @Test
    fun arrowsMoveABoxThatIsPlacedByHand() {
        remote.open()
        press()
        val before = now.frame()
        press(ChatChoice.What.BY_HAND)
        assertEquals(ChatPage.MOVE, remote.page)
        assertEquals("it doesn't jump", before, now.frame())

        remote.move(TvMove.LEFT)
        assertEquals(before.x - 24, now.frame().x, 0.01f)
        repeat(99) { remote.move(TvMove.LEFT) }
        assertEquals(24f, now.frame().x, 0.01f)
        assertNull(now.step(ChatPage.MOVE, TvMove.LEFT))
        val changes = asked.size
        remote.move(TvMove.LEFT)
        assertEquals("nothing to save", changes, asked.size)
    }

    @Test
    fun arrowsChangeTheSizeFromTheSideThatIsFree() {
        remote.open()
        press(ChatChoice.What.MESSAGES)
        remote.move(TvMove.DOWN)
        assertEquals(9, now.messages)
        remote.move(TvMove.UP)
        remote.move(TvMove.UP)
        assertEquals("no more fit", 10, now.messages)
        remote.move(TvMove.LEFT)
        assertEquals(ChatWidth.WIDE, now.width)
        assertNull(now.step(ChatPage.RESIZE, TvMove.LEFT))

        settings.value = ChatSettings(place = ChatPlace.TOP_LEFT, messages = 5)
        remote.move(TvMove.DOWN)
        remote.move(TvMove.RIGHT)
        assertEquals(6 to ChatWidth.WIDE, now.messages to now.width)
    }

    @Test
    fun aNumberThatNoLongerFitsIsLeftBehindAtOnce() {
        settings.value = ChatSettings(textSize = ChatSize.LARGE, messages = 10)
        remote.open(ChatPage.RESIZE)
        remote.move(TvMove.DOWN)
        assertEquals(6, now.messages)
    }

    @Test
    fun aDockedChatHasAWidthOfItsOwn() {
        settings.value = ChatSettings(docked = true)
        remote.open(ChatPage.RESIZE)
        remote.move(TvMove.LEFT)
        remote.move(TvMove.UP)
        assertEquals(ChatSettings(docked = true, dockedWidth = ChatWidth.WIDE), now)
    }

    @Test
    fun theBackgroundStartsAtFortyPercent() {
        settings.value = ChatSettings(background = 0)
        remote.open(ChatPage.BACKGROUND)
        assertEquals(ChatChoice.Background(40), remote.focused)
        assertEquals((40..100 step 10).map(ChatChoice::Background), remote.lines.single())
    }

    @Test
    fun highlightsAreThoseOfTheService() {
        remote.show(isShown = true, watching(stream = watched(Platform.KICK)))
        remote.open(ChatPage.HIGHLIGHTS)
        val kick = remote.lines.flatten()
        press()
        assertFalse(now.isOn(ChatHighlight.YOUR_NAME))
        remote.show(isShown = true, watching())
        assertNotEquals(kick, remote.lines.flatten())
        assertEquals(2, remote.lines.size)
    }
}
