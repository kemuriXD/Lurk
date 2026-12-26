package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.playback.ProxySettings
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module
import kotlin.time.TimeSource

/**
 * Binds the one app-wide [NowPlaying] on the app scope (`named("appScope")`). The app binds [PlayerEngine], the
 * device's `CodecSupport` and `List<StreamingPlatform>`; the core, storage and playback modules bind the rest.
 */
val playerModule: Module =
    module {
        // There is no proxy setting yet, so every stream plays direct.
        single<ProxySettingsSource> {
            val none = MutableStateFlow(ProxySettings())
            ProxySettingsSource { none }
        }
        single<LiveCheck> { PlatformLiveCheck(get()) }
        single {
            NowPlaying(
                resolver = get(),
                engine = get(),
                settings = get(),
                network = get(),
                proxy = get(),
                liveCheck = get(),
                codecs = get(),
                dispatchers = get(),
                timeSource = TimeSource.Monotonic,
                clock = get(),
                scope = get(named("appScope")),
            )
        }
    }
