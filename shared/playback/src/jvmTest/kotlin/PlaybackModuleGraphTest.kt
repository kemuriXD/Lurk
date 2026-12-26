package io.github.kemurixd.lurk.playback

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.config.RemoteConfigRepository
import io.ktor.client.HttpClient
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.verify
import kotlin.test.Test
import kotlin.time.TimeSource

/** Koin checks a module by reflection, which only the JVM offers. */
@OptIn(KoinExperimentalAPI::class)
class PlaybackModuleGraphTest {
    @Test
    fun playbackModuleIsCompleteGivenCoreBindings() {
        playbackModule.verify(
            extraTypes =
                listOf(
                    HttpClient::class,
                    DispatcherProvider::class,
                    RemoteConfigRepository::class,
                    TimeSource.WithComparableMarks::class,
                    TimeSource::class,
                    List::class,
                    Function0::class,
                    PlaybackSource::class,
                ),
        )
    }
}
