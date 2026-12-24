package io.github.kemurixd.lurk.playback

import io.github.kemurixd.lurk.core.common.DefaultDispatchers
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.AlwaysOnline
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.network.createHttpClient
import io.github.kemurixd.lurk.playback.ads.AdDetector
import io.github.kemurixd.lurk.playback.proxy.ProxyChain
import io.github.kemurixd.lurk.playback.proxy.ProxyHealth
import io.github.kemurixd.lurk.playback.proxy.ProxyTester
import io.github.kemurixd.lurk.playback.proxy.RouteClients
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.koin.core.KoinApplication
import org.koin.core.module.Module
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class PlaybackModuleTest {
    private val coreBindings =
        module {
            single<DispatcherProvider> { DefaultDispatchers }
            single<HttpClient> { createHttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }) }
            single<NetworkStatus> { AlwaysOnline }
        }

    private val apps = mutableListOf<KoinApplication>()

    private fun startApp(vararg modules: Module) = koinApplication { modules(*modules) }.also(apps::add)

    /** Singletons live in the module object, which every test shares, so each app is closed to drop them. */
    @AfterTest
    fun closeApps() = apps.forEach { it.close() }

    @Test
    fun healthChainAndRoutesAreShared() {
        val app = startApp(coreBindings, playbackModule)
        assertSame(app.koin.get<ProxyHealth>(), app.koin.get<ProxyHealth>())
        assertSame(app.koin.get<ProxyChain>(), app.koin.get<ProxyChain>())
        assertSame(app.koin.get<RouteClients>(), app.koin.get<RouteClients>())
        assertSame(app.koin.get<AdDetector>(), app.koin.get<AdDetector>())
    }

    @Test
    fun resolverWithNoSourcesReturnsNotFound() =
        runTest {
            val app = startApp(coreBindings, playbackModule)
            val resolver = app.koin.get<PlaylistResolver>()
            assertEquals(
                Outcome.Failure(LurkError.NotFound),
                resolver.resolve(TWITCH, PlaybackPrefs(), backgroundScope),
            )
        }

    @Test
    fun resolverUsesTheSourcesTheAppBinds() =
        runTest {
            val source = FakePlaybackSource(Platform.KICK)
            source.next = { Outcome.Failure(LurkError.IntegrityRequired) }
            val app = startApp(coreBindings, module { single<PlaybackSource> { source } }, playbackModule)
            val result = app.koin.get<PlaylistResolver>().resolve(KICK, PlaybackPrefs(), backgroundScope)
            assertEquals(Outcome.Failure(LurkError.IntegrityRequired), result)
            assertEquals(1, source.calls)
        }

    @Test
    fun testerIsBuiltPerSource() {
        val app = startApp(coreBindings, playbackModule)
        val a = app.koin.get<ProxyTester> { parametersOf(FakePlaybackSource() as PlaybackSource) }
        val b = app.koin.get<ProxyTester> { parametersOf(FakePlaybackSource() as PlaybackSource) }
        assertNotSame(a, b)
    }
}
