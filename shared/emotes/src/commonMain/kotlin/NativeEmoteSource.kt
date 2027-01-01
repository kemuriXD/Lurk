package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.model.Emote
import io.github.kemurixd.lurk.core.model.Platform

/**
 * One channel on one platform, as far as emote loading is concerned. [channelId] is what the platform's own emotes go
 * by: the channel's number on Twitch, its name on Kick. [userId] is what 7TV goes by: the same number on Twitch, that
 * of the person on Kick. Without it the channel has no 7TV emotes of its own.
 */
data class EmoteChannel(
    val platform: Platform,
    val channelId: String,
    val userId: String? = channelId.takeIf { platform == Platform.TWITCH },
)

/**
 * The platform's own emotes (Twitch or Kick), supplied by the platform module.
 *
 * On failure, throw: a [io.github.kemurixd.lurk.core.common.LurkException] carries its error into the source's
 * [SourceResult], and anything else becomes `LurkError.Unexpected`. A channel with no emotes returns an empty list,
 * and a 404 for a channel should be mapped to an empty list too, as [EmoteApi] does. [EmoteLoader] guards every call:
 * on a failure it keeps any stale cached list and retries in the background.
 */
fun interface NativeEmoteSource {
    suspend fun load(channel: EmoteChannel): List<Emote>
}
