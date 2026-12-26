package io.github.kemurixd.lurk.android.common.app

import android.content.Context
import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.android.common.app.network.AndroidNetworkStatus
import io.github.kemurixd.lurk.android.common.app.player.CodecProbe
import io.github.kemurixd.lurk.android.common.app.player.CurrentSession
import io.github.kemurixd.lurk.android.common.app.player.Media3PlayerEngine
import io.github.kemurixd.lurk.android.common.app.player.PlayerStatsPublisher
import io.github.kemurixd.lurk.auth.authModule
import io.github.kemurixd.lurk.core.common.commonModule
import io.github.kemurixd.lurk.core.config.configModule
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.network.networkModule
import io.github.kemurixd.lurk.core.storage.androidStorageModule
import io.github.kemurixd.lurk.core.storage.storageModule
import io.github.kemurixd.lurk.feature.browse.LIVE_NOW
import io.github.kemurixd.lurk.feature.browse.RefreshStyle
import io.github.kemurixd.lurk.feature.browse.browseModule
import io.github.kemurixd.lurk.feature.player.PlayerEngine
import io.github.kemurixd.lurk.feature.player.WatchViewModel
import io.github.kemurixd.lurk.feature.player.playerModule
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import io.github.kemurixd.lurk.platform.kick.kickModule
import io.github.kemurixd.lurk.platform.twitch.twitchModule
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.playbackModule
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val PHONE_CONTROLS_STAY = 3.seconds
private val TV_CONTROLS_STAY = 5.seconds

/**
 * Everything the core needs, for either app. The phone takes a list's new order on a refresh; a TV keeps every channel
 * in its place, because the viewer steps through the list with a remote. [refresh] says which of the two this is.
 */
fun appModules(
    context: Context,
    refresh: RefreshStyle,
): List<Module> =
    listOf(
        commonModule,
        networkModule,
        storageModule,
        androidStorageModule(context),
        configModule,
        playbackModule,
        authModule,
        twitchModule,
        kickModule,
        browseModule,
        playerModule,
        androidModule(context.applicationContext, refresh),
    )

private fun androidModule(
    context: Context,
    refresh: RefreshStyle,
): Module =
    module {
        single(named("appScope")) { appScope() }
        single<NetworkStatus> { AndroidNetworkStatus(context) }
        single<List<StreamingPlatform>> { getAll() }
        single { refresh }
        single<CodecSupport> { CodecProbe.detect() }
        single { CurrentSession() }
        single { PlayerStatsPublisher() }
        single { Media3PlayerEngine(context, get(), get()) } bind PlayerEngine::class
        viewModel {
            WatchViewModel(
                nowPlaying = get(),
                platforms = get(),
                others = get(LIVE_NOW),
                controlsStay = controlsStay(refresh),
                dispatchers = get(),
            )
        }
    }

/** How long the player's controls stay after the last press. Reaching for a remote takes longer than for a screen. */
internal fun controlsStay(refresh: RefreshStyle): Duration =
    when (refresh) {
        RefreshStyle.NEW_ORDER -> PHONE_CONTROLS_STAY
        RefreshStyle.SAME_PLACES -> TV_CONTROLS_STAY
    }

/** For work that outlives any screen. A failed job is logged by its type only, because messages can hold secrets. */
private fun appScope(): CoroutineScope =
    CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, e ->
                Logger.withTag("AppScope").e { "Background task failed: ${e::class.simpleName}" }
            },
    )
