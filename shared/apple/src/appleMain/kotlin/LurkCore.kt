package io.github.kemurixd.lurk.apple

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import co.touchlab.kermit.platformLogWriter
import io.github.kemurixd.lurk.auth.authModule
import io.github.kemurixd.lurk.chat.chatModule
import io.github.kemurixd.lurk.core.common.ScrubbingLogWriter
import io.github.kemurixd.lurk.core.common.commonModule
import io.github.kemurixd.lurk.core.config.configModule
import io.github.kemurixd.lurk.core.network.networkModule
import io.github.kemurixd.lurk.core.storage.SecureStore
import io.github.kemurixd.lurk.core.storage.storageModule
import io.github.kemurixd.lurk.emotes.emotesModule
import io.github.kemurixd.lurk.feature.browse.LIVE_NOW
import io.github.kemurixd.lurk.feature.browse.SpotlightViewModel
import io.github.kemurixd.lurk.feature.browse.TopLiveViewModel
import io.github.kemurixd.lurk.feature.browse.browseModule
import io.github.kemurixd.lurk.feature.chat.ChatViewModel
import io.github.kemurixd.lurk.feature.chat.featureChatModule
import io.github.kemurixd.lurk.feature.player.WatchViewModel
import io.github.kemurixd.lurk.feature.player.playerModule
import io.github.kemurixd.lurk.platform.kick.kickModule
import io.github.kemurixd.lurk.platform.twitch.twitchModule
import io.github.kemurixd.lurk.playback.playbackModule
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import org.koin.core.Koin
import org.koin.core.module.Module
import org.koin.dsl.koinApplication

/**
 * The shared core as the iPhone and Apple TV apps see it. The app makes one when it starts and keeps it. A second one
 * is only possible after [close], because both would share the same services.
 *
 * [tv] is true on Apple TV: lists there keep every channel in its place, and the player's controls stay longer.
 * Sign-ins are kept in [secureStore], or in the Keychain when it is null.
 *
 * Make it and call it on the main thread, and nothing after [close]. [topLive], [spotlight], [watch] and
 * [chat] return the same one every time.
 */
class LurkCore internal constructor(
    private val tv: Boolean,
    secureStore: SecureStore?,
    overrides: Module,
) {
    constructor(tv: Boolean, secureStore: SecureStore? = null) : this(tv, secureStore, Module())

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
                playerModule,
                emotesModule,
                chatModule,
                featureChatModule,
                appleModule(tv, scope, secureStore),
                overrides,
            )
        }
    internal val koin: Koin get() = app.koin
    private val viewModels = ViewModelStore()
    private var closed = false

    /** The parent of everything the core has started, for tests. */
    internal val jobs = mutableListOf<Job>(scope.coroutineContext.job)

    init {
        Logger.setLogWriters(ScrubbingLogWriter(platformLogWriter()))
    }

    /** Where the app attaches its video player and reports what it does. */
    val player: ApplePlayerEngine = koin.get()

    /** The Browse page. */
    fun topLive(): TopLiveViewModel = kept("topLive") { koin.get() }

    /** The Spotlight page. */
    fun spotlight(): SpotlightViewModel = kept("spotlight") { koin.get() }

    /** The watching screen, and with it everything that starts, pauses and stops a stream. */
    fun watch(): WatchViewModel =
        kept("watch") {
            WatchViewModel(
                nowPlaying = koin.get(),
                platforms = koin.get(),
                others = koin.get(LIVE_NOW),
                controlsStay = { controlsStay(tv, buttonsAreSteppedThrough()) },
                dispatchers = koin.get(),
            )
        }

    /** The chat of the stream that [watch] has open. It connects only while somebody collects its state. */
    fun chat(): ChatViewModel = kept("chat") { koin.get() }

    private inline fun <reified T : ViewModel> kept(
        name: String,
        make: () -> T,
    ): T =
        viewModels[name] as T?
            ?: make().also {
                viewModels.put(name, it)
                jobs += it.viewModelScope.coroutineContext.job
            }

    /**
     * Stops all running work, unloads the player and lets go of it. Whoever still collects a state from here is told
     * that it ended.
     */
    fun close() {
        if (closed) return
        closed = true
        viewModels.clear()
        // The stop that clearing asks for runs in the scope that ends here, so it would come too late.
        player.close()
        scope.cancel()
        koin.get<HttpClient>().run {
            close()
            // The client was given its engine, so it leaves that open.
            engine.close()
        }
        app.close()
    }
}
