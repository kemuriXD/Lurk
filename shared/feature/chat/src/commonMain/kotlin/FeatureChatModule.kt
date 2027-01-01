package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.emotes.EmoteLoader
import io.github.kemurixd.lurk.emotes.EmoteRegistry
import io.github.kemurixd.lurk.emotes.NativeEmoteSource
import io.github.kemurixd.lurk.emotes.seventv.CosmeticsRegistry
import io.github.kemurixd.lurk.emotes.seventv.SevenTvEventClient
import io.github.kemurixd.lurk.feature.player.NowPlaying
import io.github.kemurixd.lurk.feature.player.NowPlayingState
import io.github.kemurixd.lurk.feature.player.Phase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.module

/**
 * Binds [ChatViewModel] over one app-wide feed on the app scope (`named("appScope")`). Needs the chat, emotes, player,
 * auth and network modules and the app's `List<StreamingPlatform>`.
 */
val featureChatModule: Module =
    module {
        single<EmoteServices> { KoinEmoteServices(this) }
        single {
            ChatFeed(
                watched = get<NowPlaying>().watched(),
                platforms = get(),
                accounts = get(),
                sessions = get(),
                emotes = get(),
                network = get(),
                dispatchers = get(),
                scope = get(named("appScope")),
            )
        }
        viewModel { ChatViewModel(get()) }
    }

private class KoinEmoteServices(
    private val koin: Scope,
) : EmoteServices {
    override fun loader(
        registry: EmoteRegistry,
        native: NativeEmoteSource,
    ): EmoteLoader = koin.get { parametersOf(registry, native) }

    override fun updates(
        registry: EmoteRegistry,
        cosmetics: CosmeticsRegistry,
    ): SevenTvEventClient = koin.get { parametersOf(registry, cosmetics) }
}

private fun NowPlaying.watched(): Flow<Watched> =
    combine(state, behindLive) { now, behind ->
        Watched(now.stream?.channel, atLive = now.comes() && !now.paused && !behind)
    }

/** There is a stream, and it isn't over. */
private fun NowPlayingState.comes(): Boolean =
    when (phase) {
        Phase.Idle, Phase.Ended, Phase.Offline, is Phase.Failed -> false
        Phase.Resolving, Phase.Buffering, Phase.Reconnecting, Phase.Playing, Phase.Paused -> stream != null
    }
