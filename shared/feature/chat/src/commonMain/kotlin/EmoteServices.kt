package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.emotes.EmoteLoader
import io.github.kemurixd.lurk.emotes.EmoteRegistry
import io.github.kemurixd.lurk.emotes.NativeEmoteSource
import io.github.kemurixd.lurk.emotes.SevenTvHealth
import io.github.kemurixd.lurk.emotes.seventv.CosmeticsRegistry
import io.github.kemurixd.lurk.emotes.seventv.SevenTvEventClient

/** Makes the emote services of one channel. */
internal interface EmoteServices {
    /** One for the whole app. */
    val sevenTv: SevenTvHealth

    fun loader(
        registry: EmoteRegistry,
        native: NativeEmoteSource,
    ): EmoteLoader

    fun updates(
        registry: EmoteRegistry,
        cosmetics: CosmeticsRegistry,
    ): SevenTvEventClient
}
