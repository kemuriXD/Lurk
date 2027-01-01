package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.config.RemoteConfigRepository
import io.github.kemurixd.lurk.core.network.Backoff
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.network.WebSocketConnector
import io.github.kemurixd.lurk.core.storage.CacheStore
import io.github.kemurixd.lurk.emotes.seventv.CosmeticsRegistry
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.verify
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.TimeSource

/** Koin checks a module by reflection, which only the JVM offers. */
@OptIn(KoinExperimentalAPI::class)
class EmotesModuleGraphTest {
    @Test
    fun emotesModuleIsCompleteGivenCoreBindings() {
        emotesModule.verify(
            extraTypes =
                listOf(
                    HttpClient::class,
                    CacheStore::class,
                    RemoteConfigRepository::class,
                    WebSocketConnector::class,
                    NetworkStatus::class,
                    DispatcherProvider::class,
                    Clock::class,
                    TimeSource::class,
                    StateFlow::class,
                    NativeEmoteSource::class,
                    Backoff::class,
                    EmoteRegistry::class,
                    CosmeticsRegistry::class,
                ),
        )
    }
}
