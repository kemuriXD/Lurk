package io.github.kemurixd.lurk.feature.player

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.common.map
import io.github.kemurixd.lurk.core.model.Channel
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.CancellationException

/** Asks whether a channel is live. A `Failure` means nobody could tell, never that the stream is over. */
fun interface LiveCheck {
    suspend fun isLive(channel: ChannelRef): Outcome<Boolean>
}

/** Asks the channel's own service. */
class PlatformLiveCheck(
    private val platforms: List<StreamingPlatform>,
) : LiveCheck {
    override suspend fun isLive(channel: ChannelRef): Outcome<Boolean> = platforms.ask(channel).map { it.live != null }
}

/** [channel]'s profile from its own service. Whatever goes wrong is a `Failure`. */
internal suspend fun List<StreamingPlatform>.ask(channel: ChannelRef): Outcome<Channel> {
    val platform = firstOrNull { it.id == channel.platform } ?: return Outcome.Failure(LurkError.Unsupported)
    return try {
        platform.channel(channel)
    } catch (e: CancellationException) {
        throw e
    } catch (e: LurkException) {
        Outcome.Failure(e.error)
    } catch (
        @Suppress("TooGenericExceptionCaught") e: Exception,
    ) {
        // Only the type: messages can carry addresses.
        Logger.withTag("Channel").w { "${platform.id} call failed unexpectedly: ${e::class.simpleName}" }
        Outcome.Failure(LurkError.Unexpected)
    }
}
