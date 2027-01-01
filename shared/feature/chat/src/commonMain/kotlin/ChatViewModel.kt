package io.github.kemurixd.lurk.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.HiddenPerson
import io.github.kemurixd.lurk.feature.common.endingWith
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * The chat beside the player, always that of the open stream. It connects only while somebody collects [state], so a
 * screen that hides chat stops collecting. All of them show the same chat, however many there are.
 */
class ChatViewModel internal constructor(
    private val feed: ChatFeed,
    private val choices: ChatChoices,
    private val card: PersonCard,
) : ViewModel() {
    val state: StateFlow<ChatUiState> = feed.state.endingWith(viewModelScope)

    /** How the viewer wants chat to look. Reading it starts nothing. Changed with a [ChatSettingsIntent]. */
    val settings: StateFlow<ChatSettings> = choices.settings.endingWith(viewModelScope)

    /** The card about somebody, or null while none is open. */
    val person: StateFlow<ChatPerson?> = card.state.endingWith(viewModelScope)

    /** Everybody the viewer hid, on both services, the last one last. */
    val hiddenPeople: StateFlow<List<HiddenPerson>> =
        choices.hiddenPeople.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun onIntent(intent: ChatIntent) {
        when (intent) {
            ChatIntent.AppLeft -> feed.appLeft()
            ChatIntent.AppReturned -> feed.appReturned()
            ChatIntent.ReloadEmotes -> feed.reloadEmotes()
            is ChatIntent.Dismiss -> choices.dismiss(intent.id)
            is ChatIntent.UndoDismiss -> choices.restore(intent.id)
            is ChatPersonIntent -> onIntent(intent)
            is ChatSettingsIntent -> choices.change(intent)
        }
    }

    private fun onIntent(intent: ChatPersonIntent) {
        when (intent) {
            is ChatPersonIntent.Open -> card.open(intent.author)
            ChatPersonIntent.Close -> card.close()
            is ChatPersonIntent.Hide -> card.hide(intent.author)
            is ChatPersonIntent.Show -> choices.show(intent.platform, intent.id)
            ChatPersonIntent.OpenHistory -> card.openHistory()
            ChatPersonIntent.CloseHistory -> card.closeHistory()
            ChatPersonIntent.LoadMoreHistory -> card.loadMore()
            is ChatPersonIntent.SearchHistory -> card.search(intent.text)
        }
    }
}

sealed interface ChatIntent {
    /**
     * The app went to the background or the device to sleep: the connection closes, and what was there stays. For apps
     * whose screens go on collecting then.
     */
    data object AppLeft : ChatIntent

    data object AppReturned : ChatIntent

    /**
     * Asks every emote source again. The old emotes stay until the new ones are there, and [ChatUiState.emotes] says
     * how it goes.
     */
    data object ReloadEmotes : ChatIntent

    /** Hides a [ChatNotice] or a [ChatRow], on this device only. It stays hidden when the stream is opened again. */
    data class Dismiss(
        val id: String,
    ) : ChatIntent

    data class UndoDismiss(
        val id: String,
    ) : ChatIntent
}
