package io.github.kemurixd.lurk.android.common.ui.chat

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.ChatPictures
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureLimits
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.SheetLimits
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.pictureFile
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** What a finger on a line of chat asks for. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 35], application = Application::class)
class ChatTapTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().visible()
    private val style = ChatStyle(density = 1f, gap = 0, cardStrength = 0.22f, canBeTapped = true)
    private val tapped = ArrayList<ChatTap>()

    private val list =
        ChatListView(
            activity.get(),
            pictures =
                ChatPictures(
                    files = { pictureFile("moving.webp") },
                    limits = PictureLimits(1_000_000, SheetLimits(500_000, leastMillis = 20, onHardware = false)),
                    decoding = Dispatchers.Unconfined,
                    scope = CoroutineScope(Dispatchers.Unconfined),
                ),
            setting = Dispatchers.Unconfined,
            main = Dispatchers.Unconfined,
            canBeTapped = true,
        ).apply { onTap = tapped::add }

    init {
        activity.get().setContentView(FrameLayout(activity.get()).apply { addView(list, 262, 400) })
        settle()
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))

    private fun show(row: ChatRow) {
        list.show(listOf(row), style)
        settle()
    }

    private val line: RowView get() = list.getChildAt(0) as RowView

    private fun touch(
        x: Float,
        millis: Long = 20,
    ) {
        val at = SystemClock.uptimeMillis()
        val y = line.height / 2f
        line.dispatchTouchEvent(MotionEvent.obtain(at, at, MotionEvent.ACTION_DOWN, x, y, 0))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
        line.dispatchTouchEvent(MotionEvent.obtain(at, at + millis, MotionEvent.ACTION_UP, x, y, 0))
        settle()
    }

    private val words = ChatPiece.Text("hello there ")
    private val wave = emote()

    /** "pinto" is about 38 wide, and the emote comes after "hello there ". */
    private fun emoteIn(row: ChatRow): Float =
        RowSetter(activity.get(), style, 262)
            .set(row)
            .pictures
            .single()
            .place
            .exactCenterX()

    @Test
    fun `a name opens the person`() {
        show(message(1, words))
        touch(x = 10f)
        assertEquals(listOf<ChatTap>(ChatTap.Person(Pinto)), tapped)
    }

    @Test
    fun `an emote opens the emote, and words nothing`() {
        val row = message(1, words, wave)
        show(row)
        touch(x = 70f)
        assertEquals(emptyList<ChatTap>(), tapped)
        touch(emoteIn(row))
        assertEquals(listOf<ChatTap>(ChatTap.Emote(wave)), tapped)
    }

    @Test
    fun `a hidden emote is shown first`() {
        val row = message(1, words, wave.copy(flagged = true))
        show(row)
        touch(emoteIn(row))
        assertEquals(emptyList<ChatTap>(), tapped)
        touch(emoteIn(row))
        assertEquals(listOf<ChatTap>(ChatTap.Emote(wave.copy(flagged = true))), tapped)
    }

    @Test
    fun `holding a line anywhere in it is for the whole line`() {
        val row = message(1, words, wave)
        show(row)
        touch(emoteIn(row), millis = 1_000)
        touch(x = 70f, millis = 1_000)
        assertEquals(List<ChatTap>(2) { ChatTap.Held(row) }, tapped)
    }

    private fun finger(
        action: Int,
        y: Float = 390f,
    ) {
        val at = SystemClock.uptimeMillis()
        list.dispatchTouchEvent(MotionEvent.obtain(at, at, action, 70f, y, 0))
    }

    private val last: String
        get() =
            list
                .getChildAt(list.childCount - 1)
                .createAccessibilityNodeInfo()
                .text
                .toString()

    @Test
    fun `lines that come under a resting finger wait until it is gone`() {
        val rows = (1..40).map { message(it) }
        list.show(rows.take(30), style)
        settle()

        finger(MotionEvent.ACTION_DOWN)
        (31..40).forEach { count ->
            list.show(rows.take(count), style)
            settle()
            finger(MotionEvent.ACTION_MOVE, y = 391f)
        }
        settle()
        assertEquals(listOf<ChatTap>(ChatTap.Held(rows[29])), tapped)

        finger(MotionEvent.ACTION_UP)
        settle()
        assertEquals("pinto: message 40", last)
    }

    @Test
    fun `lines still come while somebody drags`() {
        val rows = (1..40).map { message(it) }
        list.show(rows.take(30), style)
        settle()
        var unseen = 0
        list.onPlace = { _, count -> unseen = count }

        finger(MotionEvent.ACTION_DOWN, y = 100f)
        finger(MotionEvent.ACTION_MOVE, y = 200f)
        finger(MotionEvent.ACTION_MOVE, y = 300f)
        list.show(rows, style)
        settle()

        assertEquals(10, unseen)
        finger(MotionEvent.ACTION_UP, y = 300f)
    }

    @Test
    fun `a quiet line about the chat can't be held`() {
        show(ChatRow("1", ChatRowKind.LINE, null, null, emptyList(), heading = "cup was timed out"))
        touch(x = 70f, millis = 1_000)
        assertFalse(line.isLongClickable)
        assertEquals(emptyList<ChatTap>(), tapped)
    }

    @Test
    fun `a screen reader gets to the person and to what can be done`() {
        val row = message(1, words)
        show(row)
        line.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null)
        line.performAccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, null)
        assertEquals(listOf(ChatTap.Person(Pinto), ChatTap.Held(row)), tapped)
    }

    @Test
    fun `without names a line begins with its time or its words`() {
        val row = message(1, wave)

        fun start(style: ChatStyle) =
            RowSetter(activity.get(), style, 262)
                .set(row)
                .pictures
                .single()
                .place.left
        assertEquals(0, start(style.copy(showNames = false)))
    }
}
