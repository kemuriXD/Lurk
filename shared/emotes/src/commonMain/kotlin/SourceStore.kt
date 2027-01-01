package io.github.kemurixd.lurk.emotes

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.config.RemoteConfig
import io.github.kemurixd.lurk.core.model.Emote
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.storage.CacheStore
import io.github.kemurixd.lurk.core.storage.CachedValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val CACHE_TTL = 30.minutes
private val emoteListJson = Json { ignoreUnknownKeys = true }
private val emoteListSerializer = ListSerializer(Emote.serializer())

/** The emotes one source was last known to have. [fresh] ones needn't be asked for again yet. */
internal class SavedEmotes(
    val count: Int,
    val fetchedAt: Instant,
    val fresh: Boolean,
)

/** Brings the emotes of one source from the cache or its service into [registry]. */
internal class SourceStore(
    private val api: EmoteApi,
    private val cache: CacheStore,
    private val registry: EmoteRegistry,
    private val config: StateFlow<RemoteConfig>,
    private val clock: Clock,
    private val native: NativeEmoteSource?,
) {
    private val log = Logger.withTag("EmoteLoader")
    private val setId = MutableStateFlow<String?>(null)

    val sevenTvSetId: StateFlow<String?> = setId.asStateFlow()

    /** What shows already. It may have changed live since it was saved, so the saved ones must not replace it. */
    private val shown = MutableStateFlow<Set<EmoteSource>>(emptySet())

    private class Fetched(
        val emotes: List<Emote>,
        val setId: String? = null,
    )

    /** Shows what was saved of [source], and says what that was. Null when there is nothing that can be read. */
    suspend fun showSaved(
        source: EmoteSource,
        channel: EmoteChannel,
    ): SavedEmotes? {
        val entry = cache.get(cacheKey(source, channel))
        val emotes = entry?.let(::decode) ?: return null
        if (source !in shown.value) {
            val cachedSetId = if (source == EmoteSource.SEVENTV_CHANNEL) cache.get(setKey(channel))?.value else null
            apply(source, channel, Fetched(emotes, cachedSetId))
        }
        return SavedEmotes(emotes.size, entry.fetchedAt, isFresh(entry, clock.now()))
    }

    /**
     * Fetches [source], shows it and saves it; see [EmoteApi.sevenTvGlobal] for a [probe]. Gives the number of emotes,
     * and throws when the service can't be read.
     */
    suspend fun fetch(
        source: EmoteSource,
        channel: EmoteChannel,
        probe: Boolean = false,
    ): Int {
        val fetched =
            registry.followingEdits(keyOf(source, channel)) { edits ->
                val setBefore = setId.value
                val answer = ask(source, channel, probe)
                // Edits of another set say nothing about the new one.
                apply(source, channel, answer, edits.takeIf { answer.setId == setBefore })
                answer
            }
        save(source, channel, fetched)
        return fetched.emotes.size
    }

    private suspend fun ask(
        source: EmoteSource,
        channel: EmoteChannel,
        probe: Boolean,
    ): Fetched {
        val zeroWidth =
            config.value.emotes.bttvZeroWidth
                .toSet()
        return when (source) {
            EmoteSource.SEVENTV_GLOBAL -> {
                Fetched(api.sevenTvGlobal(probe))
            }

            EmoteSource.SEVENTV_CHANNEL -> {
                api
                    .sevenTvUser(
                        channel.platform,
                        requireNotNull(channel.userId),
                        probe,
                    ).let { Fetched(it.emotes, it.emoteSetId) }
            }

            EmoteSource.BTTV_GLOBAL -> {
                Fetched(api.bttvGlobal(zeroWidth))
            }

            EmoteSource.BTTV_CHANNEL -> {
                Fetched(api.bttvUser(channel.channelId, zeroWidth))
            }

            EmoteSource.FFZ_GLOBAL -> {
                Fetched(api.ffzGlobal())
            }

            EmoteSource.FFZ_CHANNEL -> {
                Fetched(api.ffzRoom(channel.channelId))
            }

            EmoteSource.NATIVE -> {
                Fetched(requireNotNull(native).load(channel))
            }
        }
    }

    /** A cache failure is logged only: the emotes already show. */
    private suspend fun save(
        source: EmoteSource,
        channel: EmoteChannel,
        fetched: Fetched,
    ) {
        try {
            val now = clock.now()
            if (source == EmoteSource.SEVENTV_CHANNEL) {
                // An empty string means "no set", so an old id never outlives a channel that lost its set.
                cache.put(setKey(channel), fetched.setId.orEmpty(), now)
            }
            cache.put(cacheKey(source, channel), emoteListJson.encodeToString(emoteListSerializer, fetched.emotes), now)
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            log.w(e) { "Could not cache emote source $source" }
        }
    }

    private fun apply(
        source: EmoteSource,
        channel: EmoteChannel,
        fetched: Fetched,
        edits: LiveEdits? = null,
    ) {
        val key = keyOf(source, channel)
        registry.put(ProviderSet(key.provider, key.scope, fetched.emotes), edits)
        shown.update { it + source }
        if (source == EmoteSource.SEVENTV_CHANNEL) setId.value = fetched.setId?.takeIf { it.isNotEmpty() }
    }
}

private fun keyOf(
    source: EmoteSource,
    channel: EmoteChannel,
) = EmoteKey(if (source == EmoteSource.NATIVE) nativeProvider(channel.platform) else source.provider, source.scope)

private fun nativeProvider(platform: Platform): EmoteProvider =
    when (platform) {
        Platform.TWITCH -> EmoteProvider.TWITCH
        Platform.KICK -> EmoteProvider.KICK
    }

/** Younger than the TTL, and not stamped in the future (a wrong clock must not pin stale data). */
private fun isFresh(
    entry: CachedValue,
    now: Instant,
): Boolean {
    val age = now - entry.fetchedAt
    return age >= Duration.ZERO && age < CACHE_TTL
}

private fun decode(entry: CachedValue): List<Emote>? =
    try {
        emoteListJson.decodeFromString(emoteListSerializer, entry.value)
    } catch (
        @Suppress("SwallowedException") e: SerializationException,
    ) {
        null
    } catch (
        @Suppress("SwallowedException") e: IllegalArgumentException,
    ) {
        null
    }

private fun cacheKey(
    source: EmoteSource,
    channel: EmoteChannel,
): String {
    val id =
        when {
            source.scope == EmoteScope.GLOBAL -> "global"
            source == EmoteSource.SEVENTV_CHANNEL -> channel.userId
            else -> channel.channelId
        }
    return "emotes:v1:${source.name}:${channel.platform.id}:$id"
}

private fun setKey(channel: EmoteChannel): String =
    "emotes:v1:SEVENTV_CHANNEL_SET:${channel.platform.id}:${channel.userId}"
