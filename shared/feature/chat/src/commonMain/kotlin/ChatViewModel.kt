package io.github.kemurixd.lurk.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.feature.common.endingWith
import kotlinx.coroutines.flow.StateFlow

/**
 * The chat beside the player, always that of the open stream. It connects only while somebody collects [state], so a
 * screen that hides chat stops collecting. All of them show the same chat, however many there are.
 */
class ChatViewModel internal constructor(
    private val feed: ChatFeed,
    private val choices: ChatChoices,
) : ViewModel() {
    val state: StateFlow<ChatUiState> = feed.state.endingWith(viewModelScope)

    /** How the viewer wants chat to look. Reading it starts nothing. Changed with a [ChatSettingsIntent]. */
    val settings: StateFlow<ChatSettings> = choices.settings.endingWith(viewModelScope)

    fun onIntent(intent: ChatIntent) {
        when (intent) {
            ChatIntent.AppLeft -> feed.appLeft()
            ChatIntent.AppReturned -> feed.appReturned()
            ChatIntent.ReloadEmotes -> feed.reloadEmotes()
            is ChatIntent.Dismiss -> choices.dismiss(intent.id)
            is ChatIntent.UndoDismiss -> choices.restore(intent.id)
            is ChatSettingsIntent -> choices.change(intent)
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
