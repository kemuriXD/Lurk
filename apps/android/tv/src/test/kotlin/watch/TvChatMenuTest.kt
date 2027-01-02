package io.github.kemurixd.lurk.android.tv.watch

import android.app.Application
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.tv.NOW
import io.github.kemurixd.lurk.android.tv.TV
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The settings of chat and its notices on the page of a stream, by the keys of the remote. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvChatMenuTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings = mutableStateOf(ChatSettings())
    private val state = mutableStateOf(watching())
    private val notices = mutableStateOf<List<ChatNotice>>(emptyList())
    private val asked = mutableListOf<WatchIntent>()
    private var hasChat = mutableStateOf(true)
    private val remote =
        ChatRemote(settings) { change ->
            settings.value = settings.value.after(change)
            if (change is ChatIntent.Dismiss) notices.value = notices.value.filter { it.id != change.id }
        }

    private fun open() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LurkTheme {
                TvWatch(
                    state.value,
                    asked::add,
                    onLeave = {},
                    hasPicture = true,
                    now = { NOW },
                    hasChat = hasChat.value,
                    onChat = { hasChat.value = !hasChat.value },
                    chatRemote = remote,
                ) {
                    remote.notices = notices.value.map(ChatNotice::id)
                    TvChatBox(ChatUiState(rows = Said, notices = notices.value), settings.value, { NOW }, remote = it)
                }
            }
        }
        settle()
    }

    private fun settle() =
        repeat(3) {
            compose.mainClock.advanceTimeBy(200)
            compose.waitForIdle()
        }

    private fun press(keys: List<Key>) =
        keys.forEach {
            compose.onRoot().performKeyInput { pressKey(it) }
            settle()
        }

    private fun press(key: Key) = press(listOf(key))

    private fun key(
        action: Int,
        repeat: Int = 0,
    ) {
        val event = KeyEvent(0, 0, action, KeyEvent.KEYCODE_DPAD_CENTER, repeat)
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(event) }
        settle()
    }

    private fun holdChat() {
        press(Key.DirectionRight)
        key(KeyEvent.ACTION_DOWN)
        key(KeyEvent.ACTION_DOWN, repeat = 1)
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun holdingTheChatButtonOpensTheSettings() {
        open()
        holdChat()
        compose.onNodeWithTag(CHAT_MENU).assertIsDisplayed()
        key(KeyEvent.ACTION_DOWN, repeat = 2)
        key(KeyEvent.ACTION_UP)

        assertEquals("the same press chooses nothing", ChatPage.SETTINGS, remote.page)
        assertTrue("and chat stays", hasChat.value)
        compose.onNode(isFocused()).assertExists()
        compose.onNodeWithText("Position").assertIsFocused()
        compose.onNodeWithText("Hide chat").assertDoesNotExist()
    }

    @Test
    fun aShortPressStillHidesChat() {
        open()
        press(listOf(Key.DirectionRight, Key.DirectionCenter))
        assertFalse(hasChat.value)
        holdOnHidden()
    }

    private fun holdOnHidden() {
        key(KeyEvent.ACTION_DOWN)
        key(KeyEvent.ACTION_DOWN, repeat = 1)
        key(KeyEvent.ACTION_UP)
        assertEquals("there is no chat to set anything about", null, remote.page)
        assertTrue(hasChat.value)
    }

    @Test
    fun aScreenReaderOpensThemToo() {
        open()
        press(Key.DirectionRight)
        compose.onNodeWithTag(WatchSpot.Chat.tag).performSemanticsAction(SemanticsActions.OnLongClick)
        settle()
        compose.onNodeWithTag(CHAT_MENU).assertIsDisplayed()
    }

    @Test
    fun chatGoesWhereThePositionSays() {
        open()
        holdChat()
        key(KeyEvent.ACTION_UP)
        press(listOf(Key.DirectionCenter, Key.DirectionDown, Key.DirectionCenter))
        assertEquals(ChatPlace.LEFT, settings.value.place)
        assertEquals(24.dp, compose.onNodeWithTag(TvWatchTags.CHAT).getBoundsInRoot().left)
        assertTrue("the settings are across", compose.onNodeWithTag(CHAT_MENU).getBoundsInRoot().left > 480.dp)

        back()
        back()
        compose.onNodeWithTag(CHAT_MENU).assertDoesNotExist()
        assertFalse("the stream is still open", WatchIntent.Close in asked)
    }

    @Test
    fun dockedChatMakesThePictureSmaller() {
        open()
        val before = compose.onNodeWithTag(WatchSpot.Picture.tag).getBoundsInRoot()
        assertEquals(960.dp, before.right)
        settings.value = ChatSettings(docked = true)
        settle()
        val beside = compose.onNodeWithTag(WatchSpot.Picture.tag).getBoundsInRoot()
        assertEquals(636.dp, beside.right)
        assertEquals(636.dp, compose.onNodeWithTag(TvWatchTags.CHAT).getBoundsInRoot().left)

        settings.value = ChatSettings(docked = true, dockedOver = true)
        settle()
        assertEquals(before, compose.onNodeWithTag(WatchSpot.Picture.tag).getBoundsInRoot())
    }

    @Test
    fun thePictureIsWholeWithoutItsChat() {
        settings.value = ChatSettings(docked = true)
        open()
        press(listOf(Key.DirectionRight, Key.DirectionCenter))
        assertEquals(960.dp, compose.onNodeWithTag(WatchSpot.Picture.tag).getBoundsInRoot().right)
        hasChat.value = true
        state.value = watching(WatchView.ENDED)
        settle()
        assertEquals(960.dp, compose.onNodeWithTag(WatchSpot.Picture.tag).getBoundsInRoot().right)
    }

    @Test
    fun theLastHighlightCanBeReached() {
        open()
        remote.open(ChatPage.HIGHLIGHTS)
        settle()
        repeat(20) { press(Key.DirectionDown) }
        val last = compose.onNodeWithText("Mod anniversaries")
        last.assertIsDisplayed().assertIsFocused()
        val was = settings.value.isOn(ChatHighlight.MOD_ANNIVERSARIES)
        press(Key.DirectionCenter)
        assertEquals(!was, settings.value.isOn(ChatHighlight.MOD_ANNIVERSARIES))
        if (!was) last.assertIsOn()
    }

    @Test
    fun theSettingsCloseWhenTheStreamEnds() {
        open()
        remote.open()
        settle()
        state.value = watching(WatchView.ENDED)
        settle()
        assertEquals(null, remote.page)
    }

    @Test
    fun upFromTheButtonsLeadsToWhatDismissesANotice() {
        notices.value = listOf(pinned("one"), pinned("two"))
        open()
        compose.onNodeWithText("Dismiss").assertDoesNotExist()

        press(Key.DirectionUp)
        compose.onNodeWithTag(WatchSpot.Notice("two").tag).assertIsFocused()
        press(listOf(Key.DirectionUp, Key.DirectionUp))
        compose.onNodeWithTag(WatchSpot.Notice("one").tag).assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals(listOf("two"), notices.value.map { it.id })
        compose.onNodeWithTag(WatchSpot.PlayPause.tag).assertIsFocused()

        press(listOf(Key.DirectionUp, Key.DirectionDown))
        compose.onNodeWithTag(WatchSpot.PlayPause.tag).assertIsFocused()
    }

    @Test
    fun theButtonsStandBesideAChatOnTheLeft() {
        settings.value = ChatSettings(place = ChatPlace.LEFT)
        open()
        val chat = compose.onNodeWithTag(TvWatchTags.CHAT).getBoundsInRoot()
        assertTrue(compose.onNodeWithTag(WatchSpot.PlayPause.tag).getBoundsInRoot().left > chat.right)
    }
}
