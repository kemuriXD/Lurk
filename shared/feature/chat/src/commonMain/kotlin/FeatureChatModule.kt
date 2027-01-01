package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.Motion
import io.github.kemurixd.lurk.chat.PictureReport
import io.github.kemurixd.lurk.core.config.RemoteConfigRepository
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.emotes.EmoteLoader
import io.github.kemurixd.lurk.emotes.EmoteRegistry
import io.github.kemurixd.lurk.emotes.NativeEmoteSource
import io.github.kemurixd.lurk.emotes.SevenTvHealth
import io.github.kemurixd.lurk.emotes.seventv.CosmeticsRegistry
import io.github.kemurixd.lurk.emotes.seventv.SevenTvEventClient
import io.github.kemurixd.lurk.feature.player.NowPlaying
import io.github.kemurixd.lurk.feature.player.NowPlayingState
import io.github.kemurixd.lurk.feature.player.Phase
import io.github.kemurixd.lurk.feature.player.PictureClock
import io.github.kemurixd.lurk.feature.player.PictureMotion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.datetime.TimeZone
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.module
import kotlin.time.Clock

/**
 * Binds [ChatViewModel] over one app-wide feed on the app scope (`named("appScope")`). Needs the chat, emotes, player,
 * auth, storage and network modules and the app's `List<StreamingPlatform>`.
 */
val featureChatModule: Module =
    module {
        single<EmoteServices> { KoinEmoteServices(this) }
        single { ChatChoices(get(), get(), get(named("appScope"))) }
        single {
            ChatFeed(
                watched = get<NowPlaying>().watched(),
                pictureOf = { get<NowPlaying>().pictureClock.reportsOf(it) },
                platforms = get(),
                accounts = get(),
                sessions = get(),
                emotes = get(),
                choices = get(),
                network = get(),
                dispatchers = get(),
                clock = Clock.System,
                scope = get(named("appScope")),
            )
        }
        single { ChatArchive(get(), get<RemoteConfigRepository>().config) }
        single {
            PersonCard(get(), get(), get(), get(), get(), get(named("appScope")), TimeZone.currentSystemDefault())
        }
        viewModel { ChatViewModel(get(), get(), get()) }
    }

private class KoinEmoteServices(
    private val koin: Scope,
) : EmoteServices {
    override val sevenTv: SevenTvHealth get() = koin.get()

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

/** A picture of another channel is none. */
private fun PictureClock.reportsOf(channel: ChannelRef): Flow<PictureReport> =
    merge(
        picture.map { shown ->
            if (shown?.channel ==
                channel
            ) {
                PictureReport.Shown(shown.date, shown.motion.toMotion())
            } else {
                PictureReport.Gone
            }
        },
        newest(channel).map { PictureReport.Listed(it.end, it.serverTime) },
    )

private fun PictureMotion.toMotion(): Motion =
    when (this) {
        PictureMotion.MOVING -> Motion.MOVING
        PictureMotion.LOADING -> Motion.LOADING
        PictureMotion.PAUSED -> Motion.PAUSED
    }

/** There is a stream, and it isn't over. */
private fun NowPlayingState.comes(): Boolean =
    when (phase) {
        Phase.Idle, Phase.Ended, Phase.Offline, is Phase.Failed -> false
        Phase.Resolving, Phase.Buffering, Phase.Reconnecting, Phase.Playing, Phase.Paused -> stream != null
    }
