package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.emotes.EmoteSource
import io.github.kemurixd.lurk.emotes.EmoteState
import io.github.kemurixd.lurk.emotes.SevenTvTrouble
import kotlin.time.Instant

/** How the emotes of the channel stand, one entry for each place they come from. Empty until they are asked for. */
data class ChatEmotes(
    val sources: List<ChatEmoteSource> = emptyList(),
    /** Null while 7TV works. */
    val sevenTvTrouble: ChatSevenTvTrouble? = null,
)

/**
 * 7TV has trouble, so emotes may be missing or old. It was [announced] for everybody, with a [message] if there is more
 * to say, or 7TV just hasn't answered for a while.
 */
data class ChatSevenTvTrouble(
    val announced: Boolean,
    val message: String?,
)

/** The emotes of [provider]: those of this channel, or the ones it has everywhere. */
data class ChatEmoteSource(
    val provider: EmoteProvider,
    val ofChannel: Boolean,
    val state: ChatEmoteState,
)

/** [shown] is how many emotes chat has from this source meanwhile. */
sealed class ChatEmoteState {
    abstract val shown: Int

    data class Loading(
        override val shown: Int,
    ) : ChatEmoteState()

    /** [fromCache] ones were saved earlier, at [fetchedAt]. */
    data class Loaded(
        override val shown: Int,
        val fromCache: Boolean,
        val fetchedAt: Instant,
    ) : ChatEmoteState()

    /** Tried again at [nextRetryAt], or later at a time that isn't known yet. */
    data class Failed(
        val error: LurkError,
        override val shown: Int,
        val nextRetryAt: Instant?,
    ) : ChatEmoteState()

    /** The source answered, and this channel has no emotes there. */
    data object None : ChatEmoteState() {
        override val shown: Int get() = 0
    }
}

internal fun Map<EmoteSource, EmoteState>.toChatEmotes(
    platform: Platform,
    trouble: SevenTvTrouble?,
) = ChatEmotes(
    // In the order of the sources, not of their answers.
    EmoteSource.entries.mapNotNull { source ->
        this[source]?.let { ChatEmoteSource(source.providerOn(platform), source.ofChannel, it.toChat()) }
    },
    trouble?.let { ChatSevenTvTrouble(it.announced, it.message) },
)

private val EmoteSource.ofChannel: Boolean get() = scope == EmoteScope.CHANNEL

private fun EmoteSource.providerOn(platform: Platform): EmoteProvider =
    when {
        this != EmoteSource.NATIVE -> provider
        platform == Platform.KICK -> EmoteProvider.KICK
        else -> EmoteProvider.TWITCH
    }

private fun EmoteState.toChat(): ChatEmoteState =
    when (this) {
        is EmoteState.Loading -> ChatEmoteState.Loading(shown)
        is EmoteState.Loaded -> ChatEmoteState.Loaded(count, fromCache, fetchedAt)
        is EmoteState.Failed -> ChatEmoteState.Failed(error, shown, nextRetryAt)
        EmoteState.None -> ChatEmoteState.None
    }
