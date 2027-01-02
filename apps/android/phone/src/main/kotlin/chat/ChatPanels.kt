package io.github.kemurixd.lurk.android.phone.chat

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import io.github.kemurixd.lurk.android.common.ui.chat.ChatTap
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.chat.ChatAuthor
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import io.github.kemurixd.lurk.feature.chat.ChatPersonIntent
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** What can be open over chat. */
internal sealed interface ChatPage {
    /** What can be done about a message that was held. */
    data class Line(
        val row: ChatRow,
    ) : ChatPage

    /** The same for a notice, which is either a [row] of the chat or a [card] above it. */
    data class Notice(
        val id: String,
        val highlight: ChatHighlight,
        val row: ChatRow? = null,
        val card: ChatNotice? = null,
    ) : ChatPage

    data class Person(
        val author: ChatAuthor,
    ) : ChatPage

    /** All that an archive has kept of them. */
    data class History(
        val author: ChatAuthor,
    ) : ChatPage

    data class Emote(
        val emote: ChatPiece.Emote,
    ) : ChatPage

    data object Settings : ChatPage

    data object Highlights : ChatPage
}

/** Says what was just done, and takes it back with [undo]. */
internal data class ChatNote(
    val text: Int,
    @param:DrawableRes val icon: Int,
    val undo: ChatIntent,
    /** For a [text] that names somebody. */
    val name: String? = null,
)

/** The pages that are open over chat, each on top of the one it was opened from. */
@Stable
internal class ChatPanels(
    val onIntent: (ChatIntent) -> Unit,
    /** Shows a page of the web in a browser. */
    val onLink: (String) -> Unit = {},
) {
    private val pages = mutableStateListOf<ChatPage>()

    val top: ChatPage? get() = pages.lastOrNull()
    val hasBelow: Boolean get() = pages.size > 1

    /** The one that all others were opened from. */
    val first: ChatPage? get() = pages.firstOrNull()

    var note by mutableStateOf<ChatNote?>(null)

    fun open(page: ChatPage) {
        when (page) {
            is ChatPage.Person -> onIntent(ChatPersonIntent.Open(page.author))
            is ChatPage.History -> onIntent(ChatPersonIntent.OpenHistory)
            else -> Unit
        }
        pages += page
    }

    fun back() {
        when (pages.removeLastOrNull()) {
            is ChatPage.Person -> onIntent(ChatPersonIntent.Close)
            is ChatPage.History -> onIntent(ChatPersonIntent.CloseHistory)
            else -> Unit
        }
    }

    fun close() {
        while (pages.isNotEmpty()) back()
    }

    fun onTap(tap: ChatTap) {
        when (tap) {
            is ChatTap.Link -> onLink(tap.url)
            is ChatTap.Person -> open(ChatPage.Person(tap.author))
            is ChatTap.Emote -> open(ChatPage.Emote(tap.emote))
            is ChatTap.Held -> open(tap.row.held())
        }
    }

    /** The same for the line that a page is about, which is already held. */
    fun onTapInside(tap: ChatTap) {
        if (tap !is ChatTap.Held) onTap(tap)
    }

    fun dismiss(
        id: String,
        card: ChatNotice? = null,
    ) {
        onIntent(ChatIntent.Dismiss(id))
        close()
        val (text, icon) = card.dismissed
        note = ChatNote(text, icon, ChatIntent.UndoDismiss(id))
    }

    /** Leaves out all that [author] writes. Hiding can't be taken back elsewhere yet, so the note offers it. */
    fun hide(
        author: ChatAuthor,
        platform: Platform?,
    ) {
        onIntent(ChatPersonIntent.Hide(author))
        close()
        if (platform == null) return
        val undo = ChatPersonIntent.Show(platform, author.id)
        note = ChatNote(R.string.chat_person_hidden, CommonR.drawable.ic_chat_eyeoff, undo, author.name)
    }
}

/** Highlights that are somebody's own message in the first place, and only stand out. */
private val OF_A_PERSON =
    setOf(
        ChatHighlight.YOUR_NAME,
        ChatHighlight.FIRST_MESSAGES,
        ChatHighlight.HIGHLIGHTED_MESSAGES,
        ChatHighlight.POWER_UPS,
    )

private fun ChatRow.held(): ChatPage {
    val highlight = switch
    val isMessage = author != null && (highlight == null || highlight in OF_A_PERSON)
    return if (isMessage || highlight == null) ChatPage.Line(this) else ChatPage.Notice(id, highlight, row = this)
}

private val ChatNotice?.dismissed: Pair<Int, Int>
    get() =
        when (this) {
            is ChatNotice.Pin -> R.string.chat_pin_dismissed to CommonR.drawable.ic_chat_pin
            is ChatNotice.Poll -> R.string.chat_poll_dismissed to CommonR.drawable.ic_chat_poll
            is ChatNotice.Prediction -> R.string.chat_prediction_dismissed to CommonR.drawable.ic_chat_poll
            is ChatNotice.HypeTrain -> R.string.chat_train_dismissed to CommonR.drawable.ic_chat_train
            null -> R.string.chat_notice_dismissed to CommonR.drawable.ic_chat_close
        }

/** Those for the chat of [channel]. Another one's are closed. */
@Composable
internal fun rememberChatPanels(
    channel: ChannelRef,
    onIntent: (ChatIntent) -> Unit,
): ChatPanels {
    val links = LocalUriHandler.current
    val send by rememberUpdatedState(onIntent)
    return remember(channel, links) {
        // Nothing on this phone may be able to open it.
        ChatPanels({ send(it) }, { if (it.isOfTheWeb) runCatching { links.openUri(it) } })
    }
}

private val String.isOfTheWeb: Boolean get() = startsWith("https://", true) || startsWith("http://", true)
