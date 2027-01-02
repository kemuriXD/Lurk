package io.github.kemurixd.lurk.android.tv.watch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kemurixd.lurk.android.common.app.ShownChat
import io.github.kemurixd.lurk.android.tv.Moves
import io.github.kemurixd.lurk.android.tv.Presses
import io.github.kemurixd.lurk.android.tv.TvMove
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState

/**
 * What the remote does with chat: its settings, which have all the keys while they are open, and the notices above
 * the lines. The lines themselves are only looked at.
 */
@Stable
internal class ChatRemote(
    settings: State<ChatSettings>,
    private val onIntent: (ChatIntent) -> Unit = {},
) {
    val settings: ChatSettings by settings

    /** Whose chat it is. Each service has highlights of its own. */
    var platform: Platform? by mutableStateOf(null)
        private set

    /** Chat is on the page, beside the picture or over it. */
    var isShown by mutableStateOf(false)
        private set

    /** Those that can be dismissed, from top to bottom. */
    var notices: List<String> by mutableStateOf(emptyList())

    /** The pages that are open, each with the line that has the focus. */
    private val open = mutableStateListOf<Pair<ChatPage, ChatChoice?>>()

    /** What had the focus when the key went down. The press that opened the settings ends in them, and is none. */
    var pressed by mutableStateOf<ChatChoice?>(null)
        private set

    /** The page with the keys, or null while the settings are closed. */
    val page: ChatPage? get() = open.lastOrNull()?.first

    val lines: List<List<ChatChoice>> get() = page?.let { settings.choices(it, platform) }.orEmpty()

    val focused: ChatChoice?
        get() {
            val all = lines.flatten()
            return open.lastOrNull()?.second?.takeIf { it in all } ?: all.firstOrNull()
        }

    /** Takes in what the page shows. The settings go with the chat they are about. */
    fun show(
        isShown: Boolean,
        stream: WatchUiState,
    ) {
        this.isShown = isShown
        platform = stream.stream?.channel?.platform
        if (!isShown || stream.switching) open.clear()
    }

    fun open(page: ChatPage = ChatPage.SETTINGS) {
        val chosen = settings.choices(page, platform).flatten().firstOrNull(settings::isChosen)
        open += page to chosen
    }

    /** Closes the page on top, and returns false when there is none. */
    fun goBack(): Boolean = open.removeLastOrNull() != null

    fun focus(choice: ChatChoice) {
        val page = page ?: return
        if (choice in lines.flatten()) open[open.lastIndex] = page to choice
    }

    fun move(way: TvMove) {
        val page = page ?: return
        if (!page.isList) {
            settings.step(page, way)?.let(onIntent)
            return
        }
        val all = lines.flatten()
        val by = if (way == TvMove.UP) -1 else 1
        if (way == TvMove.UP || way == TvMove.DOWN) all.getOrNull(all.indexOf(focused) + by)?.let(::focus)
    }

    fun press(choice: ChatChoice) {
        focus(choice)
        settings.choose(choice).forEach(onIntent)
        if (choice is ChatChoice.Open) open(choice.page)
    }

    fun dismiss(notice: String) = onIntent(ChatIntent.Dismiss(notice))

    /** Takes every key that steers while the settings are open. Those of the player still play and pause. */
    fun on(event: KeyEvent): Boolean {
        val page = page
        if (page == null || (event.key !in Presses && event.key !in Moves)) return false
        val isDown = event.type == KeyEventType.KeyDown
        val way = Moves[event.key]
        when {
            way != null -> if (isDown) move(way)
            !page.isList -> if (isDown && event.nativeKeyEvent.repeatCount == 0) turnPage(page)
            isDown -> if (event.nativeKeyEvent.repeatCount == 0) pressed = focused
            else -> release()
        }
        return true
    }

    private fun release() {
        val choice = pressed
        pressed = null
        if (choice != null && choice == focused) press(choice)
    }

    /** From moving the box to its size, and from its size back. */
    private fun turnPage(page: ChatPage) {
        if (page == ChatPage.MOVE) open(ChatPage.RESIZE) else goBack()
    }
}

@Composable
internal fun rememberChatRemote(chat: ShownChat): ChatRemote {
    val settings = chat.settings.collectAsStateWithLifecycle()
    // It is another chat each time the page is drawn, and where the viewer is mustn't be forgotten with it.
    val send by rememberUpdatedState(chat.onIntent)
    return remember { ChatRemote(settings) { send(it) } }
}
