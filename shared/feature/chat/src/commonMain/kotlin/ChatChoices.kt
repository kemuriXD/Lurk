package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ChatPreferences
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.storage.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/** What the viewer chose about chat, for every stream alike. Kept in [store]. */
internal class ChatChoices(
    private val store: SettingsStore,
    private val dispatchers: DispatcherProvider,
    private val scope: CoroutineScope,
) {
    /** The defaults until the saved ones have been read. */
    val settings: StateFlow<ChatSettings> =
        store.settings.map { it.chat }.stateIn(scope + dispatchers.default, SharingStarted.Eagerly, ChatSettings())

    /** What a session has to know of them. The first value is the saved one. */
    val preferences: Flow<ChatPreferences> =
        store.settings.map { ChatPreferences(highlights = it.chat.highlightTypes()) }.distinctUntilChanged()

    fun change(intent: ChatSettingsIntent) {
        scope.launch(dispatchers.default) { store.update { it.copy(chat = it.chat.with(intent)) } }
    }
}
