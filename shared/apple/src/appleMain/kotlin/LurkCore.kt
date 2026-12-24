package io.github.kemurixd.lurk.apple

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import co.touchlab.kermit.platformLogWriter
import io.github.kemurixd.lurk.auth.authModule
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.common.ScrubbingLogWriter
import io.github.kemurixd.lurk.core.common.commonModule
import io.github.kemurixd.lurk.core.config.configModule
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.network.networkModule
import io.github.kemurixd.lurk.core.storage.SecureStore
import io.github.kemurixd.lurk.core.storage.storageModule
import io.github.kemurixd.lurk.feature.browse.TopLiveViewModel
import io.github.kemurixd.lurk.feature.browse.browseModule
import io.github.kemurixd.lurk.platform.kick.kickModule
import io.github.kemurixd.lurk.platform.twitch.twitchModule
import io.github.kemurixd.lurk.playback.PlaybackPrefs
import io.github.kemurixd.lurk.playback.PlaylistResolver
import io.github.kemurixd.lurk.playback.ResolvedStream
import io.github.kemurixd.lurk.playback.playbackModule
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import org.koin.core.module.Module
import org.koin.dsl.koinApplication

private const val TOP_LIVE = "topLive"

/**
 * The shared core as the iPhone and Apple TV apps see it. The app makes one when it starts and keeps it. A second one
 * is only possible after [close], because both would share the same services.
 *
 * Sign-ins are kept in [secureStore], or in the Keychain when it is null. Call [topLive] and [close] on the main
 * thread, and nothing after [close].
 */
class LurkCore internal constructor(
    secureStore: SecureStore?,
    overrides: Module,
) {
    constructor(secureStore: SecureStore? = null) : this(secureStore, Module())

    internal val scope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Default +
                CoroutineExceptionHandler { _, e ->
                    // Only the type: messages can carry secrets.
                    Logger.withTag("AppScope").e { "Background task failed: ${e::class.simpleName}" }
                },
        )
    private val app =
        koinApplication {
            modules(
                commonModule,
                networkModule,
                storageModule,
                configModule,
                playbackModule,
                authModule,
                twitchModule,
                kickModule,
                browseModule,
                appleModule(scope, secureStore),
                overrides,
            )
        }
    private val viewModels = ViewModelStore()
    private var closed = false

    /** The parent of everything the core has started, for tests. */
    internal val jobs = mutableListOf<Job>(scope.coroutineContext.job)

    init {
        Logger.setLogWriters(ScrubbingLogWriter(platformLogWriter()))
    }

    /** The Top Live list. Every call returns the same one. */
    fun topLive(): TopLiveViewModel =
        viewModels[TOP_LIVE] as TopLiveViewModel?
            ?: app.koin.get<TopLiveViewModel>().also {
                viewModels.put(TOP_LIVE, it)
                jobs += it.viewModelScope.coroutineContext.job
            }

    /** Finds the stream of a live channel. Close its session when playback ends; [close] does so too. */
    suspend fun resolve(channel: ChannelRef): Outcome<ResolvedStream> =
        app.koin.get<PlaylistResolver>().resolve(channel, PlaybackPrefs(), scope)

    /** Stops all running work. Whoever still collects a state from here is told that it ended. */
    fun close() {
        if (closed) return
        closed = true
        viewModels.clear()
        scope.cancel()
        app.koin.get<HttpClient>().run {
            close()
            // The client was given its engine, so it leaves that open.
            engine.close()
        }
        app.close()
    }
}
