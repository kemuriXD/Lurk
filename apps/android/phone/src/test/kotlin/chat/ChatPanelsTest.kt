package io.github.kemurixd.lurk.android.phone.chat

import android.app.Application
import android.content.ClipboardManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.recyclerview.widget.RecyclerView
import io.github.kemurixd.lurk.android.common.app.ShownChat
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.phone.watch.Maple
import io.github.kemurixd.lurk.android.phone.watch.NOW
import io.github.kemurixd.lurk.android.phone.watch.Said
import io.github.kemurixd.lurk.android.phone.watch.WatchScreen
import io.github.kemurixd.lurk.android.phone.watch.Wren
import io.github.kemurixd.lurk.android.phone.watch.line
import io.github.kemurixd.lurk.android.phone.watch.notice
import io.github.kemurixd.lurk.android.phone.watch.waitForChat
import io.github.kemurixd.lurk.android.phone.watch.watching
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.SidewaysChat
import io.github.kemurixd.lurk.feature.chat.ChatConnection
import io.github.kemurixd.lurk.feature.chat.ChatDay
import io.github.kemurixd.lurk.feature.chat.ChatHistory
import io.github.kemurixd.lurk.feature.chat.ChatHistoryState
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import io.github.kemurixd.lurk.feature.chat.ChatPerson
import io.github.kemurixd.lurk.feature.chat.ChatPersonIntent
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatSettingsIntent
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchView
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SITE = "https://archive.invalid/softserve"
private val SIDEWAYS = DpSize(915.dp, 412.dp)
private val UPRIGHT = DpSize(412.dp, 915.dp)

/** What opens over chat, from a finger on it to what it changes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w920dp-h920dp-mdpi")
class ChatPanelsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val lines = MutableStateFlow(ChatUiState(rows = Said, connection = ChatConnection.CONNECTED))
    private val settings = MutableStateFlow(ChatSettings())
    private val person = MutableStateFlow<ChatPerson?>(null)
    private val asked = mutableListOf<ChatIntent>()
    private val closed = mutableListOf<WatchIntent>()
    private val opened = mutableListOf<String>()
    private var size by mutableStateOf(UPRIGHT)

    private fun show() {
        val links =
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
        val state = watching(WatchView.PLAYING)
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides links) {
                LurkTheme {
                    Box(Modifier.size(size)) {
                        WatchScreen(
                            state,
                            onIntent = closed::add,
                            onTurn = {},
                            hasPicture = true,
                            now = { NOW },
                            insets = WindowInsets(top = 50.dp),
                            chat = ShownChat(lines, settings, asked::add, person),
                        )
                    }
                }
            }
        }
        compose.waitForChat()
    }

    private fun find(view: View): RecyclerView? =
        when (view) {
            is RecyclerView -> view
            is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
            else -> null
        }

    private val last: View
        get() = find(compose.activity.window.decorView)!!.let { it.getChildAt(it.childCount - 1) }

    private fun act(action: Int) {
        compose.runOnUiThread { last.performAccessibilityAction(action, null) }
        compose.waitForChat()
    }

    private fun hold() = act(AccessibilityNodeInfo.ACTION_LONG_CLICK)

    /** On the name, near the start of the line. */
    private fun tapTheName() {
        compose.runOnUiThread {
            val at = SystemClock.uptimeMillis()
            listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
                last.dispatchTouchEvent(
                    MotionEvent.obtain(at, at + 10, it, last.paddingLeft + 30f, last.height / 2f, 0),
                )
            }
        }
        compose.waitForChat()
    }

    private fun press(text: String) {
        compose.onNode(hasClickAction() and (hasText(text) or hasContentDescription(text))).performClick()
        compose.waitForChat()
    }

    private fun goBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForChat()
    }

    private fun end(row: ChatRow) {
        lines.value = lines.value.copy(rows = Said + row)
    }

    private val hers = line(60, Maple, "that save")

    private val history =
        ChatHistory(ChatHistoryState.READY, SITE, listOf(ChatDay(NOW, listOf(line(61, Maple, "an old one")))))

    private fun openMaple(history: ChatHistory? = null) {
        end(hers)
        person.value = ChatPerson(Maple, watching(WatchView.PLAYING).stream!!.channel, rows = listOf(hers))
        size = SIDEWAYS
        show()
        tapTheName()
        if (history == null) return
        press("Full history")
        person.value = person.value!!.copy(history = history)
        compose.waitForChat()
    }

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun aHeldMessageCanBeCopied() {
        end(line(60, Maple, "that save"))
        show()
        hold()
        compose.onNodeWithText("Reply").assertIsNotEnabled()
        press("Copy message")
        val kept = compose.activity.getSystemService(ClipboardManager::class.java).primaryClip!!
        assertEquals("that save", kept.getItemAt(0).text)
        compose.onNodeWithText("Copy message").assertDoesNotExist()
    }

    @Test
    fun hidingSomebodyCanBeTakenBackForAMoment() {
        end(hers)
        show()
        hold()
        press("Hide messages from maple_")
        press("Undo")
        assertEquals(
            listOf<ChatIntent>(
                ChatPersonIntent.Hide(Maple),
                ChatPersonIntent.Show(Platform.TWITCH, Maple.id),
            ),
            asked,
        )
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test
    fun aHeldNoticeCanBeDismissedAndItsKindTurnedOff() {
        end(notice(60, HighlightType.TWITCH_SUB, "maple_ gifted 5 subs"))
        show()
        hold()
        press("Turn off subs and gifts")
        hold()
        press("Dismiss")
        compose.onNodeWithText("Notice dismissed").assertExists()
        press("Undo")
        assertEquals(
            listOf(
                ChatSettingsIntent.SetHighlight(ChatHighlight.SUBS_AND_GIFTS, on = false),
                ChatIntent.Dismiss("60"),
                ChatIntent.UndoDismiss("60"),
            ),
            asked,
        )
    }

    @Test
    fun aCardAboveChatCanBeHeldToo() {
        val pin = ChatNotice.Pin("pin", line(1, Maple, "be kind"), by = "softserve", paid = false, endsAt = null)
        lines.value = lines.value.copy(notices = listOf(pin))
        show()
        compose.onNodeWithText("Pinned by softserve").performTouchInput { longClick() }
        compose.waitForChat()
        press("Dismiss")
        compose.onNodeWithText("Pinned message dismissed").assertExists()
        assertEquals(listOf<ChatIntent>(ChatIntent.Dismiss("pin")), asked)
    }

    @Test
    fun theNoteGoesByItself() {
        end(hers)
        show()
        hold()
        press("Hide messages from maple_")
        compose.mainClock.advanceTimeBy(6_000)
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test
    fun aNameOpensThePersonAndNothingIsAskedOfAnArchive() {
        openMaple()
        compose.onNodeWithText("Messages since you joined").assertExists()
        compose.onNodeWithText("Mention").assertIsNotEnabled()
        compose.onNodeWithText("Channel").assertIsNotEnabled()
        assertEquals(listOf<ChatIntent>(ChatPersonIntent.Open(Maple)), asked)

        press("Back")
        assertEquals(ChatPersonIntent.Close, asked.last())
        compose.onNodeWithText("Messages since you joined").assertDoesNotExist()
    }

    @Test
    fun theHistoryLeadsBackToThePerson() {
        openMaple(history)
        assertEquals(ChatPersonIntent.OpenHistory, asked.last())
        compose.onNodeWithText("Today").assertExists()
        goBack()
        assertEquals(ChatPersonIntent.CloseHistory, asked.last())
        compose.onNodeWithText("Messages since you joined").assertExists()
        goBack()
        assertEquals(ChatPersonIntent.Close, asked.last())
        assertEquals(emptyList<WatchIntent>(), closed)
    }

    @Test
    fun theHistoryIsSearchedAndOpenedInABrowser() {
        openMaple(history)
        compose.onNodeWithContentDescription("Search their messages").performTextInput("save")
        assertEquals(ChatPersonIntent.SearchHistory("save"), asked.last())
        press("Open in the browser")
        assertEquals(listOf(SITE), opened)
    }

    @Test
    fun olderOnesAreAskedForAtTheEndEvenAfterAnEmptyPage() {
        openMaple(history.copy(hasMore = true))

        fun count() = asked.count { it == ChatPersonIntent.LoadMoreHistory }
        assertEquals(1, count())
        person.value = person.value!!.copy(history = history.copy(hasMore = true, loadingMore = true))
        compose.waitForChat()
        assertEquals(1, count())
        person.value = person.value!!.copy(history = history.copy(hasMore = true))
        compose.waitForChat()
        assertEquals(2, count())
    }

    @Test
    fun whileSearchingOlderOnesWaitForAPress() {
        openMaple(history.copy(days = emptyList(), search = "save", hasMore = true))
        assertTrue(ChatPersonIntent.LoadMoreHistory !in asked)
        press("Look in older messages")
        assertEquals(ChatPersonIntent.LoadMoreHistory, asked.last())
    }

    @Test
    fun anArchiveWithNothingSaysSo() {
        openMaple(history.copy(days = emptyList()))
        compose.onNodeWithText("Nothing kept for maple_").assertExists()
    }

    @Test
    fun anArchiveThatDoesNotAnswerIsAskedAgain() {
        openMaple(history.copy(state = ChatHistoryState.CANT_LOAD, days = emptyList()))
        press("Try again")
        assertEquals(2, asked.count { it == ChatPersonIntent.OpenHistory })
        press("Open Lurkology")
        assertEquals(listOf(SITE), opened)
    }

    @Test
    fun chatIsSetFromItsButton() {
        show()
        press("Chat settings")
        press("Show times")
        compose
            .onNode(hasContentDescription("Text size") and hasProgressBarRangeInfo(ProgressBarRangeInfo(2f, 0f..4f, 3)))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
        press("Highlights")
        compose.onNodeWithText("Only on Twitch").assertExists()
        compose.onNodeWithText("Subs and gifts").assertIsOn()
        settings.value = settings.value.withHighlight(ChatHighlight.SUBS_AND_GIFTS, false)
        compose.waitForChat()
        compose.onNodeWithText("Subs and gifts").assertIsOff()
        compose.onNodeWithText("Watch streaks").performScrollTo().performClick()
        press("Back")
        press("Reload emotes")
        val isOn = ChatSettings().isOn(ChatHighlight.WATCH_STREAKS)
        assertEquals(
            listOf(
                ChatSettingsIntent.ShowTimes(true),
                ChatSettingsIntent.SetTextSize(ChatSize.LARGEST),
                ChatSettingsIntent.SetHighlight(ChatHighlight.WATCH_STREAKS, !isOn),
                ChatIntent.ReloadEmotes,
            ),
            asked,
        )
    }

    /** What is set there is seen in chat, at the right. */
    @Test
    fun chatOverThePictureIsSetAtTheLeftWithItsBackground() {
        settings.value = ChatSettings(sideways = SidewaysChat.OVER)
        size = SIDEWAYS
        show()
        press("Chat settings")
        assertEquals(
            0f,
            compose
                .onNodeWithTag(PANEL_TAG)
                .getUnclippedBoundsInRoot()
                .left.value,
            1f,
        )
        compose
            .onNode(hasContentDescription("Background") and hasClickAction().not())
            .performSemanticsAction(SemanticsActions.SetProgress) { it(8f) }
        assertEquals(listOf<ChatIntent>(ChatSettingsIntent.SetBackground(40)), asked)
    }

    @Test
    fun whatIsOpenStaysWhenThePhoneIsTurned() {
        end(hers)
        show()
        hold()
        size = SIDEWAYS
        compose.waitForChat()
        compose.onNodeWithText("Copy message").assertExists()
        val panel = compose.onNodeWithTag(PANEL_TAG).getUnclippedBoundsInRoot()
        assertEquals(555f, panel.left.value, 1f)
        assertEquals(915f, panel.right.value, 1f)
    }
}
