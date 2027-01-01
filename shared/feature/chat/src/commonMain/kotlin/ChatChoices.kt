package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ChatPreferences
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.HiddenPerson
import io.github.kemurixd.lurk.core.model.Platform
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

    /** Newest last. */
    val hiddenPeople: Flow<List<HiddenPerson>> = store.settings.map { it.hiddenPeople }.distinctUntilChanged()

    /** The notices and lines that the viewer sent away, by ID. */
    val dismissed: Flow<Set<String>> = store.settings.map { it.dismissed.toSet() }.distinctUntilChanged()

    /** What the chat of a channel on [platform] leaves out. */
    fun filter(platform: Platform): Flow<ChatFilter> =
        store.settings
            .map { all ->
                ChatFilter(
                    highlights = ChatHighlight.entries.filterTo(HashSet(), all.chat::isOn),
                    dismissed = all.dismissed.toSet(),
                    hidden = all.hiddenPeople.on(platform),
                )
            }.distinctUntilChanged()

    fun hide(person: HiddenPerson) =
        update {
            it.copy(
                hiddenPeople = (it.hiddenPeople.without(person.platform, person.id) + person).takeLast(MOST_HIDDEN),
            )
        }

    fun show(
        platform: Platform,
        id: String,
    ) = update { it.copy(hiddenPeople = it.hiddenPeople.without(platform, id)) }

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
        const val MOST_HIDDEN = 1_000
    }
}

private fun List<HiddenPerson>.without(
    platform: Platform,
    id: String,
) = filterNot { it.platform == platform && it.id == id }

/** What isn't shown: the notices of every type not in [highlights], the [dismissed] and all from the [hidden]. */
internal data class ChatFilter(
    val highlights: Set<ChatHighlight> = ChatHighlight.entries.toSet(),
    val dismissed: Set<String> = emptySet(),
    val hidden: HiddenPeople = HiddenPeople(),
) {
    fun lets(row: ChatRow) = row.id !in dismissed && row.author?.let(hidden::has) != true

    fun lets(notice: ChatNotice) =
        notice.switch in highlights && notice.id !in dismissed &&
            (notice as? ChatNotice.Pin)?.row?.author?.let(hidden::has) != true
}
