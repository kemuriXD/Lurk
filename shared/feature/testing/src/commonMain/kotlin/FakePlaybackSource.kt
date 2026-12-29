package io.github.kemurixd.lurk.feature.testing

import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.playback.AdPolicy
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.PlaybackGrant
import io.github.kemurixd.lurk.playback.PlaybackSource
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndIncrement

/**
 * A [PlaybackSource] that counts its grants and records the codecs each one was asked for. By default every grant
 * succeeds with [grantFor]: the first with [MASTER], later ones with [MASTER_2]. [onGrant] runs before the answer,
 * so a test can hold a grant open.
 */
@OptIn(ExperimentalAtomicApi::class)
class FakePlaybackSource(
    override val platform: Platform = Platform.TWITCH,
    override val adPolicy: AdPolicy =
        if (platform == Platform.TWITCH) AdPolicy.TWITCH_DETECT_AND_PROXY else AdPolicy.UNTOUCHED,
) : PlaybackSource {
    private val count = AtomicInt(0)
    private val seenCodecs = AtomicReference(emptyList<CodecSupport>())

    val calls: Int get() = count.load()

    /** The codecs each grant was asked for, in order. */
    val codecsSeen: List<CodecSupport> get() = seenCodecs.load()

    var onGrant: suspend (call: Int) -> Unit = {}
    var next: (call: Int) -> Outcome<PlaybackGrant> = { call -> Outcome.Success(grantFor(call)) }

    override suspend fun grant(
        channel: ChannelRef,
        codecs: CodecSupport,
    ): Outcome<PlaybackGrant> {
        while (true) {
            val before = seenCodecs.load()
            if (seenCodecs.compareAndSet(before, before + codecs)) break
        }
        val call = count.fetchAndIncrement()
        onGrant(call)
        return next(call)
    }

    companion object {
        const val MASTER = "https://usher.example/api/channel/hls/streamer1.m3u8?token=secret"
        const val MASTER_2 = "https://usher.example/api/channel/hls/streamer1.m3u8?token=renewed"

        /** A low-latency grant for [MASTER] on the first call, [MASTER_2] after. */
        fun grantFor(call: Int): PlaybackGrant =
            PlaybackGrant(masterUrl = if (call == 0) MASTER else MASTER_2, lowLatencyCapable = true)
    }
}
