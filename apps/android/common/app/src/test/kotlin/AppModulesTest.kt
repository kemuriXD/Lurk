package io.github.kemurixd.lurk.android.common.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.app.player.Media3PlayerEngine
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.browse.RefreshStyle
import io.github.kemurixd.lurk.feature.browse.SpotlightViewModel
import io.github.kemurixd.lurk.feature.browse.TopLiveViewModel
import io.github.kemurixd.lurk.feature.player.NowPlaying
import io.github.kemurixd.lurk.feature.player.PlayerEngine
import io.github.kemurixd.lurk.feature.player.WatchViewModel
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.Koin
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppModulesTest {
    private fun withGraph(
        refresh: RefreshStyle,
        check: Koin.() -> Unit,
    ) {
        val app =
            koinApplication {
                modules(appModules(ApplicationProvider.getApplicationContext(), refresh))
            }
        try {
            app.koin.check()
        } finally {
            app.koin.get<CoroutineScope>(named("appScope")).cancel()
            app.close()
        }
    }

    private fun Koin.resolveEverythingAScreenNeeds() {
        get<TopLiveViewModel>()
        get<SpotlightViewModel>()
        get<WatchViewModel>()
        assertSame(get<NowPlaying>(), get<NowPlaying>())
        // The one the picture is taken from is the one that plays.
        assertSame<PlayerEngine>(get<Media3PlayerEngine>(), get<PlayerEngine>())
        assertEquals(setOf(Platform.TWITCH, Platform.KICK), get<List<StreamingPlatform>>().map { it.id }.toSet())
    }

    @Test
    fun thePhoneGraphResolves() =
        withGraph(RefreshStyle.NEW_ORDER) {
            resolveEverythingAScreenNeeds()
            assertEquals(RefreshStyle.NEW_ORDER, get())
        }

    @Test
    fun theTvGraphResolves() =
        withGraph(RefreshStyle.SAME_PLACES) {
            resolveEverythingAScreenNeeds()
            assertEquals(RefreshStyle.SAME_PLACES, get())
        }

    @Test
    fun controlsStayLongerOnTv() {
        assertEquals(3.seconds, controlsStay(RefreshStyle.NEW_ORDER))
        assertEquals(5.seconds, controlsStay(RefreshStyle.SAME_PLACES))
    }
}
