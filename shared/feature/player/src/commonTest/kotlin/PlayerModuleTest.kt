package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.AlwaysOnline
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.network.createHttpClient
import io.github.kemurixd.lurk.core.storage.SettingsStore
import io.github.kemurixd.lurk.feature.testing.FakePlayerEngine
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.inMemorySettingsStore
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.ProxySettings
import io.github.kemurixd.lurk.playback.playbackModule
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.koin.core.Koin
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.time.Clock

class PlayerModuleTest {
    @Test
    fun moduleBindsOneNowPlayingGivenTheAppBindings() =
        runTest {
            withApp { assertSame(get<NowPlaying>(), get<NowPlaying>()) }
        }

    @Test
    fun noProxyIsUsed() =
        runTest {
            withApp { assertEquals(ProxySettings(), get<ProxySettingsSource>().settings().value) }
        }

    private fun TestScope.withApp(block: Koin.() -> Unit) {
        val app =
            koinApplication {
                modules(
                    module {
                        single<DispatcherProvider> { TestDispatchers(StandardTestDispatcher(testScheduler)) }
                        single<HttpClient> { createHttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }) }
                        single<NetworkStatus> { AlwaysOnline }
                        single<SettingsStore> { inMemorySettingsStore() }
                        single<Clock> { Clock.System }
                        single<CoroutineScope>(named("appScope")) { backgroundScope }
                        single<PlayerEngine> { FakePlayerEngine() }
                        single { CodecSupport.H264_ONLY }
                        single<List<StreamingPlatform>> { Platform.entries.map { FakeStreamingPlatform(it) } }
                    },
                    playbackModule,
                    playerModule,
                )
            }
        try {
            app.koin.block()
        } finally {
            // Koin keeps a single's instance in the shared module object; closing drops it for the next test.
            app.close()
        }
    }
}
