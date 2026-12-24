package io.github.kemurixd.lurk.smoke

import io.github.kemurixd.lurk.auth.SessionRepository
import io.github.kemurixd.lurk.core.config.RemoteConfigRepository
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.WebSocketConnector
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import io.github.kemurixd.lurk.playback.PlaybackSource
import io.github.kemurixd.lurk.playback.PlaylistResolver
import kotlin.test.Test
import kotlin.test.assertNotNull

class SmokeGraphTest {
    @Test
    fun resolvesEveryDefinitionTheChecksUse() {
        SmokeGraph().use { graph ->
            val koin = graph.koin
            Platform.entries.forEach { p ->
                assertNotNull(koin.getAll<PlaybackSource>().firstOrNull { it.platform == p })
                assertNotNull(koin.getAll<StreamingPlatform>().firstOrNull { it.id == p })
            }
            koin.get<SessionRepository>()
            koin.get<RemoteConfigRepository>()
            koin.get<WebSocketConnector>()
            koin.get<PlaylistResolver>()
        }
    }
}
