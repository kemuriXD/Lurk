package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ChatPreferences
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.storage.AppSettings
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

    val highlights: Flow<Set<ChatHighlight>> =
        settings.map { ChatHighlight.entries.filterTo(HashSet(), it::isOn) }.distinctUntilChanged()

    /** The notices and lines that the viewer sent away. */
    val dismissed: StateFlow<Set<String>> =
        store.settings
            .map { it.dismissed.toSet() }
            .stateIn(scope + dispatchers.default, SharingStarted.Eagerly, emptySet())

    fun dismiss(id: String) = update { it.copy(dismissed = (it.dismissed - id + id).takeLast(MOST_DISMISSED)) }

    fun restore(id: String) = update { it.copy(dismissed = it.dismissed - id) }

    fun change(intent: ChatSettingsIntent) {
        update { it.copy(chat = it.chat.with(intent)) }
    }

    private fun update(change: (AppSettings) -> AppSettings) {
        scope.launch(dispatchers.default) { store.update(change) }
    }

    private companion object {
        const val MOST_DISMISSED = 200
    }
}
