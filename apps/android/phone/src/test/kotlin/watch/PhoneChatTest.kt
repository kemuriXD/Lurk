package io.github.kemurixd.lurk.android.phone.watch

import android.app.Application
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.recyclerview.widget.RecyclerView
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.phone.chat.ChatPage
import io.github.kemurixd.lurk.android.phone.chat.ChatPanels
import io.github.kemurixd.lurk.android.phone.chat.rememberChatPanels
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.chat.ChatConnection
import io.github.kemurixd.lurk.feature.chat.ChatEmotes
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import io.github.kemurixd.lurk.feature.chat.ChatPicture
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatRules
import io.github.kemurixd.lurk.feature.chat.ChatSevenTvTrouble
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Duration.Companion.seconds

private const val PIN = "Giveaway closes at half time."

private val Channel = ChannelRef(Platform.TWITCH, "softserve")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-mdpi")
class PhoneChatTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(ChatUiState())
    private val asked = mutableListOf<ChatIntent>()
    private val opened = mutableListOf<String>()
    private lateinit var panels: ChatPanels

    private fun show(first: ChatUiState) {
        state = first.copy(connection = ChatConnection.CONNECTED)
        val links =
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides links) {
                LurkTheme {
                    Box(Modifier.size(412.dp, 500.dp)) {
                        panels = rememberChatPanels(Channel, asked::add)
                        PhoneChat(state, ChatSettings(), panels, now = { NOW })
                    }
                }
            }
        }
        compose.waitForChat()
    }

    private fun show(rows: IntRange) = ChatUiState(rows = rows.map { line(it, Pinto, "message $it") })

    private val list: RecyclerView get() = find(compose.activity.window.decorView)!!

    private fun find(view: View): RecyclerView? =
        when (view) {
            is RecyclerView -> view
            is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
            else -> null
        }

    private val last: View get() = list.getChildAt(list.childCount - 1)

    private fun said(line: View) = line.createAccessibilityNodeInfo().text.toString()

    private fun tap(
        line: View,
        x: Float,
    ) {
        compose.runOnUiThread {
            val at = SystemClock.uptimeMillis()
            listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
                line.dispatchTouchEvent(MotionEvent.obtain(at, at + 10, it, x, line.height - 10f, 0))
            }
        }
        compose.waitForChat()
    }

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun newMessagesAreCountedWhileScrolledUpAndLeadBackToTheEnd() {
        show(show(1..60))
        compose.onNodeWithText("new message", substring = true).assertDoesNotExist()
        compose.runOnUiThread { list.scrollBy(0, -500) }
        val read = said(list.getChildAt(2))

        state = show(1..61)
        compose.waitForChat()
        compose.onNodeWithText("1 new message").assertExists()
        state = show(1..72)
        compose.waitForChat()
        assertEquals(read, said(list.getChildAt(2)))

        compose.onNodeWithText("12 new messages").performClick()
        compose.waitForChat()
        assertEquals("pinto: message 72", said(last))
        compose.onNodeWithText("new message", substring = true).assertDoesNotExist()
    }

    @Test
    fun aLostConnectionIsSaidOverTheLinesThatStay() {
        show(show(1..60))
        state = state.copy(connection = ChatConnection.RECONNECTING)
        compose.waitForChat()
        compose.onNodeWithText("Reconnecting to chat").assertExists()
        assertEquals("pinto: message 60", said(last))
    }

    @Test
    fun aPinOpensClosesAndCanBePutAway() {
        val pin = ChatNotice.Pin("pin", line(1, Maple, PIN), by = "softserve", paid = false, endsAt = null)
        show(show(1..5).copy(notices = listOf(pin)))
        compose.onNodeWithText("Pinned by softserve").assertExists()

        compose.onNodeWithContentDescription("Show all of it").performClick()
        compose.onNodeWithContentDescription("Show less").performClick()
        compose.onNodeWithContentDescription("Show all of it").assertExists()

        compose.onNodeWithContentDescription("Hide").performClick()
        assertEquals(listOf<ChatIntent>(ChatIntent.Dismiss("pin")), asked)
    }

    @Test
    fun sevenTvCanBeAskedAgainAndItsNoteComesBackWithTheNextTrouble() {
        val trouble = ChatEmotes(sevenTvTrouble = ChatSevenTvTrouble(announced = false, message = null))
        val note = "7TV isn't responding. Trying again."
        show(show(1..5).copy(emotes = trouble))
        compose.onNodeWithText("Reload").performClick()
        assertEquals(listOf<ChatIntent>(ChatIntent.ReloadEmotes), asked)

        compose.onNodeWithContentDescription("Hide").performClick()
        compose.onNodeWithText(note).assertDoesNotExist()

        state = state.copy(emotes = ChatEmotes())
        compose.waitForIdle()
        state = state.copy(emotes = trouble)
        compose.onNodeWithText(note).assertExists()
    }

    /** The word that it is over comes a little later than its time is up. */
    @Test
    fun aPollWhoseTimeIsUpSaysNoTime() {
        val poll = ChatNotice.Poll("poll", "Which way?", emptyList(), isOver = false, endsAt = NOW + 72.seconds)
        show(show(1..5).copy(notices = listOf(poll)))
        compose.onNodeWithText("Poll, 1:12 left").assertExists()

        state = state.copy(notices = listOf(poll.copy(endsAt = NOW)))
        compose.onNodeWithText("Poll").assertExists()
    }

    @Test
    fun aHypeTrainSaysHowFarItIs() {
        show(show(1..5).copy(notices = listOf(ChatNotice.HypeTrain("train", 3, 64, NOW + 130.seconds))))
        compose.onNodeWithText("Hype Train, 2:10 left").assertExists()
        compose.onNodeWithText("Level 3").assertExists()
        compose.onNodeWithText("64%").assertExists()
    }

    @Test
    fun aPaidPinSaysWhatWasPaid() {
        val row = line(1, Pinto, "best game of the night").copy(heading = "pinto sent 500 Kicks")
        show(show(1..5).copy(notices = listOf(ChatNotice.Pin("pin", row, "pinto", paid = true, endsAt = null))))
        compose.onNodeWithText("pinto sent 500 Kicks").assertExists()
        compose.onNodeWithText("Pinned", substring = true).assertDoesNotExist()
    }

    /** The same with and without lines behind them. */
    @Test
    fun noLineShowsAboveOrBetweenTwoCards() {
        val pin = ChatNotice.Pin("pin", line(1, Maple, PIN), by = "softserve", paid = false, endsAt = null)
        show(show(1..60).copy(notices = listOf(pin, pin.copy(id = "other"))))
        val withLines =
            (0..30 step 6).map {
                compose.runOnUiThread { list.scrollBy(0, -6) }
                compose.waitForChat()
                aroundTheCards()
            }
        state = state.copy(rows = emptyList())
        compose.waitForChat()
        val without = aroundTheCards()
        withLines.forEach { assertEquals(without, it) }
    }

    private fun aroundTheCards(): List<Color> {
        val picture = compose.onRoot().captureToImage().toPixelMap()
        val (first, second) =
            compose.onAllNodesWithText("Pinned by softserve").fetchSemanticsNodes().map { it.boundsInRoot }
        return ((0 until 8) + (first.bottom.toInt() until second.top.toInt())).flatMap { y ->
            (40 until 370).map { picture[it, y] }
        }
    }

    @Test
    fun whoMayWriteIsSaid() {
        show(show(1..5))
        compose.onNodeWithText("only", substring = true).assertDoesNotExist()
        state = state.copy(rules = ChatRules(slowSeconds = 5, followersOnlyMinutes = 0, emotesOnly = true))
        compose.onNodeWithText("Emotes only, followers only, slow mode 5 s").assertExists()
    }

    @Test
    fun writingComesLater() {
        show(show(1..5))
        compose.onNodeWithText("Sign in to chat").assertIsNotEnabled()
    }

    @Test
    fun onlyTheLinkInALineOpens() {
        val link = ChatPiece.Link("clips.invalid/save", "https://clips.invalid/save")
        show(ChatUiState(rows = listOf(line(1, Wren, link, ChatPiece.Text(" look")))))
        tap(last, x = 5f + 20)
        assertEquals(emptyList<String>(), opened)
        tap(last, x = 120f)
        assertEquals(listOf("https://clips.invalid/save"), opened)
    }

    @Test
    fun aScreenReaderOpensTheLinkOfALine() {
        val link = ChatPiece.Link("clips.invalid/save", "https://clips.invalid/save")
        show(ChatUiState(rows = listOf(line(1, Wren, ChatPiece.Text("look "), link))))
        compose.runOnUiThread { last.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null) }
        assertEquals(listOf("https://clips.invalid/save"), opened)
    }

    @Test
    fun aLinkToAnythingButTheWebStaysShut() {
        show(ChatUiState(rows = listOf(line(1, Wren, ChatPiece.Link("x".repeat(20), "intent://x")))))
        tap(last, x = 120f)
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun aHiddenEmoteIsShownOnATapAndOpensOnTheNext() {
        val picture = ChatPicture(32, 32, listOf(EmoteImage(1, "https://pictures.invalid/a.webp")))
        val hidden =
            ChatPiece.Emote("a", "a", EmoteProvider.SEVENTV, EmoteScope.CHANNEL, picture, flagged = true)
        show(ChatUiState(rows = listOf(line(1, Dashh, hidden))))
        tap(last, x = 70f)
        assertNull(panels.top)
        tap(last, x = 70f)
        assertEquals(ChatPage.Emote(hidden), panels.top)
    }
}
