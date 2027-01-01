package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.model.Emote
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

private typealias Sources = Map<EmoteKey, List<Emote>>

private typealias Personal = Map<String, List<Emote>>

private val SCOPES = listOf(EmoteScope.CHANNEL, EmoteScope.GLOBAL)
private val THIRD_PARTY = listOf(EmoteProvider.SEVENTV, EmoteProvider.BTTV, EmoteProvider.FFZ)
private val NATIVE = listOf(EmoteProvider.TWITCH, EmoteProvider.KICK)

/** Highest priority first: channel then global for third parties, then the platform's own emotes. */
private val PRIORITY: List<EmoteKey> =
    SCOPES.flatMap { scope -> THIRD_PARTY.map { EmoteKey(it, scope) } } +
        SCOPES.flatMap { scope -> NATIVE.map { EmoteKey(it, scope) } }

/** Stores [emotes] under [key]; an empty list removes the key so "nothing" has one representation. */
private fun Sources.withSource(
    key: EmoteKey,
    emotes: List<Emote>,
): Sources = if (emotes.isEmpty()) this - key else this + (key to emotes)

/** One emote that came, or went when [emote] is null. */
internal class EmoteEdit(
    val id: String,
    val emote: Emote?,
)

/** What changed live under [key] since somebody began to follow it. The last edit of each emote is enough. */
internal class LiveEdits(
    val key: EmoteKey,
) {
    private val noted = MutableStateFlow<List<EmoteEdit>>(emptyList())
    val all: List<EmoteEdit> get() = noted.value

    fun note(edit: EmoteEdit) = noted.update { edits -> edits.filterNot { it.id == edit.id } + edit }
}

private fun List<Emote>.with(edit: EmoteEdit): List<Emote> = filterNot { it.id == edit.id } + listOfNotNull(edit.emote)

private fun build(
    generation: Int,
    sources: Map<EmoteKey, List<Emote>>,
    personal: Map<String, List<Emote>>,
): EmoteSnapshot {
    val merged = HashMap<String, Emote>()
    for (key in PRIORITY) {
        sources[key]?.forEach { if (it.name !in merged) merged[it.name] = it }
    }
    val picker =
        sources.values
            .flatten()
            .filter { !it.hiddenInPicker && it.scope != EmoteScope.PERSONAL }
            .groupBy { it.provider }
            .mapValues { (_, list) -> list.sortedBy { it.name.lowercase() } }
    return EmoteSnapshot(
        generation = generation,
        sources = sources,
        personalLists = personal,
        merged = merged,
        personal = personal.mapValues { (_, list) -> list.associateBy { it.name } },
        pickerEmotes = picker,
    )
}

/**
 * The emotes of one channel. Every mutation runs through [MutableStateFlow.update] over immutable data, so
 * concurrent callers never lose an update and no lock is needed. Each one publishes a new [EmoteSnapshot] with a
 * higher generation and a freshly merged lookup map.
 */
class EmoteRegistry {
    private val state = MutableStateFlow(EmoteSnapshot.EMPTY)
    private val followed = MutableStateFlow<List<LiveEdits>>(emptyList())
    val snapshot: StateFlow<EmoteSnapshot> = state

    private fun mutate(change: (Sources, Personal) -> Pair<Sources, Personal>) {
        state.update { current ->
            val (sources, personal) = change(current.sources, current.personalLists)
            if (sources == current.sources && personal == current.personalLists) {
                current
            } else {
                build(current.generation + 1, sources, personal)
            }
        }
    }

    /** Replaces everything held for [ProviderSet.provider] in [ProviderSet.scope]. */
    fun put(set: ProviderSet) = put(set, edits = null)

    /** Replaces them too, and makes [edits] again: they are newer than [set], which was on its way meanwhile. */
    internal fun put(
        set: ProviderSet,
        edits: LiveEdits?,
    ) {
        val key = EmoteKey(set.provider, set.scope)
        do {
            val known = edits?.all
            val emotes = known.orEmpty().fold(set.emotes) { emotes, edit -> emotes.with(edit) }
            mutate { s, p -> s.withSource(key, emotes) to p }
        } while (edits?.all !== known)
    }

    /** Keeps what is added and removed under [key] while [block] runs. */
    internal suspend fun <T> followingEdits(
        key: EmoteKey,
        block: suspend (LiveEdits) -> T,
    ): T {
        val edits = LiveEdits(key)
        followed.update { it + edits }
        try {
            return block(edits)
        } finally {
            followed.update { it - edits }
        }
    }

    fun addEmote(
        provider: EmoteProvider,
        scope: EmoteScope,
        emote: Emote,
    ) = edit(EmoteKey(provider, scope), EmoteEdit(emote.id, emote))

    fun removeEmote(
        provider: EmoteProvider,
        scope: EmoteScope,
        emoteId: String,
    ) = edit(EmoteKey(provider, scope), EmoteEdit(emoteId, emote = null))

    /** Noted before it is made, so that a [put] at the same time finds it in one place or the other. */
    private fun edit(
        key: EmoteKey,
        edit: EmoteEdit,
    ) {
        followed.value.forEach { if (it.key == key) it.note(edit) }
        mutate { s, p -> s.withSource(key, s[key].orEmpty().with(edit)) to p }
    }

    fun putPersonal(
        userId: String,
        emotes: List<Emote>,
    ) = mutate { s, p -> s to (p + (userId to emotes)) }

    fun removePersonal(userId: String) = mutate { s, p -> s to (p - userId) }
}
