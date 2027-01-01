package io.github.kemurixd.lurk.android.common.ui.chat

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.ChatPictures
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureLimits
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.SheetLimits
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.pictureFile
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 35], application = Application::class)
class ChatListViewTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().visible()
    private val style = ChatStyle(density = 1f, gap = 14, cardStrength = 0.22f)
    private val asked = ArrayList<String>()
    private var place = true to 0

    private val list =
        ChatListView(
            activity.get(),
            pictures =
                ChatPictures(
                    files = { url -> pictureFile("moving.webp").also { asked += url } },
                    limits = PictureLimits(1_000_000, SheetLimits(500_000, leastMillis = 20, onHardware = false)),
                    decoding = Dispatchers.Unconfined,
                    scope = CoroutineScope(Dispatchers.Unconfined),
                ),
            setting = Dispatchers.Unconfined,
            main = Dispatchers.Unconfined,
        ).apply { onPlace = { atEnd, unseen -> place = atEnd to unseen } }

    init {
        activity.get().setContentView(FrameLayout(activity.get()).apply { addView(list, 262, 400) })
        settle()
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    private fun show(rows: List<ChatRow>) {
        list.show(rows, style)
        settle()
    }

    private val lines: List<RowView> get() = (0 until list.childCount).map { list.getChildAt(it) as RowView }

    private fun textOf(line: View): String = line.createAccessibilityNodeInfo().text.toString()

    private fun seen(): List<String> = lines.map(::textOf)

    private fun scrollUp() {
        list.scrollBy(0, -1_000)
        settle()
    }

    private fun rows(range: IntRange) = range.map { message(it) }

    private val hundred = rows(1..100)

    @Test
    fun `it is at the end and stays there`() {
        show(hundred)
        assertEquals("pinto: message 100", seen().last())
        assertEquals(400, lines.last().bottom)

        show(hundred.drop(5) + rows(101..105))

        assertEquals("pinto: message 105", seen().last())
        assertEquals(true to 0, place)
    }

    @Test
    fun `a few lines stand at the bottom`() {
        show(rows(1..2))

        assertEquals(400, lines.last().bottom)
    }

    @Test
    fun `a thousand at once are one step, and only those on screen are made`() {
        show(hundred)
        list.show(rows(1_001..2_000), style)
        settle()

        assertEquals("pinto: message 2000", seen().last())
        assertTrue("${list.childCount}", list.childCount < 20)
    }

    /** The line at the top of what is read, and where it is. */
    private fun read(): Pair<String, Int> = lines.first { it.lineTop >= 0 }.let { textOf(it) to it.top }

    @Test
    fun `scrolled up, the line that is read stays when others come and go`() {
        show(hundred)
        scrollUp()
        val before = read()
        assertFalse(list.isAtEnd)

        show(hundred.drop(30) + rows(101..130))

        assertEquals(before, read())
        assertEquals(false to 30, place)
    }

    @Test
    fun `scrolled up, the line that is read stays when emotes arrive late`() {
        show(hundred)
        scrollUp()
        val before = read()

        show(hundred.map { if (textOf(it) == before.first) it else it.copy(pieces = it.pieces + emote()) })

        assertEquals(before, read())
        assertEquals(false to 0, place)
    }

    private fun textOf(row: ChatRow) = "pinto: " + (row.pieces.first() as ChatPiece.Text).text

    @Test
    fun `the way back to the end`() {
        show(hundred)
        scrollUp()
        show(hundred + rows(101..112))
        assertEquals(false to 12, place)

        list.goToEnd()
        settle()

        assertEquals("pinto: message 112", seen().last())
        assertEquals(true to 0, place)
        show(hundred + rows(101..113))
        assertEquals("pinto: message 113", seen().last())
    }

    @Test
    fun `scrolling back down by hand stays at the end again`() {
        show(hundred)
        scrollUp()
        list.scrollBy(0, 5_000)
        settle()

        assertEquals(true to 0, place)
    }

    @Test
    fun `a line that hasn't changed isn't made anew`() {
        show(hundred)
        val before = lines.associateBy(::textOf)

        show(hundred + message(101))

        val kept = lines.associateBy(::textOf).filterKeys { it in before }
        assertTrue(kept.size > 5)
        kept.forEach { (text, line) -> assertSame(before[text], line) }
    }

    @Test
    fun `a line cut off at the top is left out where nobody scrolls`() {
        list.showsWholeLinesOnly = true
        show(hundred)

        val (whole, cut) = lines.partition { it.lineTop >= 0 }
        assertTrue(cut.isNotEmpty())
        assertTrue(cut.all { it.visibility == View.INVISIBLE })
        assertTrue(whole.all { it.visibility == View.VISIBLE })
    }

    @Test
    fun `only pictures on screen are loaded`() {
        show(List(100) { message(it, emote("e$it")) })

        assertTrue("$asked", asked.size in 5..15)
        assertTrue(asked.any { "e99/" in it })
    }

    @Test
    fun `an emptied chat can fill again`() {
        show(hundred)
        scrollUp()
        show(emptyList())
        assertEquals(0, list.childCount)
        assertEquals(true to 0, place)

        show(rows(200..300))

        assertEquals("pinto: message 300", seen().last())
    }
}
