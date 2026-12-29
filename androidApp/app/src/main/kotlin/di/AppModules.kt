package io.github.kemurixd.lurk.di

import android.content.Context
import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.auth.authModule
import io.github.kemurixd.lurk.chat.chatModule
import io.github.kemurixd.lurk.core.common.commonModule
import io.github.kemurixd.lurk.core.config.configModule
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.network.networkModule
import io.github.kemurixd.lurk.core.storage.androidStorageModule
import io.github.kemurixd.lurk.core.storage.storageModule
import io.github.kemurixd.lurk.emotes.emotesModule
import io.github.kemurixd.lurk.feature.accounts.accountsModule
import io.github.kemurixd.lurk.feature.browse.RefreshStyle
import io.github.kemurixd.lurk.feature.browse.browseModule
import io.github.kemurixd.lurk.feature.channel.channelModule
import io.github.kemurixd.lurk.feature.common.featureCommonModule
import io.github.kemurixd.lurk.feature.following.followingModule
import io.github.kemurixd.lurk.feature.search.searchModule
import io.github.kemurixd.lurk.login.AndroidCookieJar
import io.github.kemurixd.lurk.login.CookieJar
import io.github.kemurixd.lurk.network.AndroidNetworkStatus
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import io.github.kemurixd.lurk.platform.kick.kickModule
import io.github.kemurixd.lurk.platform.twitch.twitchModule
import io.github.kemurixd.lurk.playback.playbackModule
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module

private val log = Logger.withTag("AppScope")

/**
 * The scope `authModule` and the platform modules use for work that outlives any screen.
 * A job that throws is logged by exception class only (messages can carry secrets) and does not end the process.
 */
val appScopeModule: Module =
    module {
        single(named("appScope")) {
            val handler =
                CoroutineExceptionHandler { _, e -> log.e { "Background task failed: ${e::class.simpleName}" } }
            CoroutineScope(SupervisorJob() + Dispatchers.Default + handler)
        }
    }

/** Every bound platform as one list, so each view model resolves the same `List<StreamingPlatform>` with `get()`. */
val platformsModule: Module =
    module {
        single<List<StreamingPlatform>> { getAll() }
    }

/** What the HTTP client consults before sending: the device's connectivity. */
fun androidNetworkModule(context: Context): Module =
    module {
        single<NetworkStatus> { AndroidNetworkStatus(context) }
    }

/** A phone takes a live list's new order as soon as a refresh brings it. */
val refreshStyleModule: Module =
    module {
        single { RefreshStyle.NEW_ORDER }
    }

/** The login WebView's cookie store. */
val loginModule: Module =
    module {
        single<CookieJar> { AndroidCookieJar() }
    }

/** Every Koin module the app starts with. Feature and platform modules join this list as they are built. */
fun appModules(context: Context): List<Module> =
    listOf(
        commonModule,
        networkModule,
        androidNetworkModule(context),
        storageModule,
        androidStorageModule(context),
        configModule,
        emotesModule,
        chatModule,
        playbackModule,
        appScopeModule,
        authModule,
        twitchModule,
        kickModule,
        platformsModule,
        featureCommonModule,
        followingModule,
        browseModule,
        refreshStyleModule,
        searchModule,
        channelModule,
        accountsModule,
        loginModule,
    )
