package io.github.kemurixd.lurk.android.common.app.layout

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.app.appModules
import io.github.kemurixd.lurk.android.common.app.player.PlaybackService
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.feature.player.PlayerEngine
import io.github.kemurixd.lurk.feature.testing.FakePlayerEngine
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.Koin
import org.koin.core.KoinApplication
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LayoutSwitchTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val engine = FakePlayerEngine()
    private val main = StandardTestDispatcher()
    private var graph: KoinApplication? = null

    /** What had happened by each restart: the choice on file, and how often the player had been stopped. */
    private val restarts = mutableListOf<Pair<AppLayout?, Int>>()

    private fun coreIn(shown: AppLayout): Koin =
        koinApplication {
            modules(
                appModules(app, shown) +
                    module {
                        single<PlayerEngine> { engine }
                        single<DispatcherProvider> { TestDispatchers(main) }
                    },
            )
        }.also { graph = it }.koin

    private fun switchIn(shown: AppLayout): LayoutSwitch {
        val koin = coreIn(shown)
        return LayoutSwitch(app, shown, koin.get(), koin.get(named("appScope")), koin.get()) {
            restarts += LayoutChoice(app).saved to engine.stopCalls
        }
    }

    private fun settle() = main.scheduler.advanceUntilIdle()

    @After
    fun tearDown() {
        graph?.koin?.get<CoroutineScope>(named("appScope"))?.cancel()
        graph?.close()
    }

    @Test
    fun choosingTheOtherLayoutSavesStopsAndThenStartsAgain() {
        val switch = switchIn(AppLayout.PHONE)

        assertTrue(switch.choose(AppLayout.TV))
        settle()

        assertEquals(listOf<Pair<AppLayout?, Int>>(AppLayout.TV to 1), restarts)
        assertEquals(AppLayout.TV, switch.choice)
    }

    @Test
    fun thePlayerServiceIsStoppedSoTheSystemDoesNotBringItBack() {
        switchIn(AppLayout.PHONE).choose(AppLayout.TV)
        settle()

        assertEquals(PlaybackService::class.java.name, shadowOf(app).nextStoppedService?.component?.className)
    }

    @Test
    fun theChoiceCanBeUndoneFromTheOtherLayout() {
        LayoutChoice(app).save(AppLayout.TV)
        val switch = switchIn(AppLayout.TV)

        assertTrue(switch.choose(null))
        settle()

        assertEquals(listOf<Pair<AppLayout?, Int>>(null to 1), restarts)
        assertNull(switch.choice)
    }

    @Test
    fun aChoiceThatChangesNothingOnScreenOnlySaves() {
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
        val switch = switchIn(AppLayout.TV)

        assertTrue(switch.choose(AppLayout.TV))
        settle()

        assertEquals(AppLayout.TV, switch.choice)
        assertTrue(restarts.isEmpty())
        assertEquals(0, engine.stopCalls)
    }

    @Test
    fun aChoiceThatCannotBeSavedLeavesEverythingRunning() {
        // A file where the folder of the saved choices should be: nothing can be written there.
        val folder = File(app.applicationInfo.dataDir, "shared_prefs")
        folder.deleteRecursively()
        folder.writeText("")
        val switch = switchIn(AppLayout.PHONE)

        assertFalse(switch.choose(AppLayout.TV))
        settle()

        assertTrue(restarts.isEmpty())
        assertEquals(0, engine.stopCalls)
    }

    @Test
    fun theAppStartsAgainFromAnotherProcess() {
        val home = ComponentName(app, "Home")
        shadowOf(app.packageManager).addActivityIfNotPresent(home)
        shadowOf(app.packageManager).addIntentFilterForActivity(
            home,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )

        coreIn(AppLayout.PHONE).get<LayoutSwitch>().choose(AppLayout.TV)
        settle()

        assertEquals(
            "com.jakewharton.processphoenix.PhoenixActivity",
            shadowOf(app).nextStartedActivity?.component?.className,
        )
    }
}
