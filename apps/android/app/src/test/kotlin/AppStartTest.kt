package io.github.kemurixd.lurk.android.app

import android.app.ActivityManager
import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.os.Process
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.view.drawToBitmap
import androidx.media3.session.MediaSession
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.app.player.PlaybackService
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.feature.browse.RefreshStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.koin.mp.KoinPlatform
import org.koin.mp.KoinPlatformTools
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AppStartTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val packages = app.packageManager
    private val mainActivity = MainActivity::class.java.name

    @After
    fun tearDown() = stopKoin()

    /** Starts the app over on a device that has just become a TV: the test's own start came before it could say so. */
    private fun startOnATv() {
        stopKoin()
        shadowOf(packages).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
        app.onCreate()
    }

    private fun assertDarkPage() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                shadowOf(Looper.getMainLooper()).idle()
                val page = it.window.decorView.drawToBitmap()
                assertEquals(Tokens.dark.background.toArgb(), page.getPixel(page.width / 2, page.height / 2))
            }
        }
    }

    @Test
    fun aPhoneStartsOnAnEmptyDarkPage() = assertDarkPage()

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun aTvStartsOnAnEmptyDarkPage() {
        startOnATv()
        assertDarkPage()
    }

    @Test
    fun aPhoneShowsThePhoneScreensAndRefreshesLikeOne() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithTag("phone").assertExists()
            compose.onNodeWithTag("tv").assertDoesNotExist()
        }
        assertEquals(RefreshStyle.NEW_ORDER, KoinPlatform.getKoin().get<RefreshStyle>())
    }

    @Test
    fun aTvShowsTheTvScreensAndRefreshesLikeOne() {
        startOnATv()

        // Opened the way an installer's "Open" does it, which says nothing about a TV.
        ActivityScenario.launch<MainActivity>(packages.getLaunchIntentForPackage(app.packageName)!!).use {
            compose.onNodeWithTag("tv").assertExists()
            compose.onNodeWithTag("phone").assertDoesNotExist()
        }
        assertEquals(RefreshStyle.SAME_PLACES, KoinPlatform.getKoin().get<RefreshStyle>())
    }

    @Test
    fun everyWayInOpensTheOneActivity() {
        listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER).forEach { home ->
            val open = Intent(Intent.ACTION_MAIN).addCategory(home).setPackage(app.packageName)
            assertEquals(listOf(mainActivity), packages.queryIntentActivities(open, 0).map { it.activityInfo.name })
        }
        assertEquals(mainActivity, packages.getLaunchIntentForPackage(app.packageName)?.component?.className)
        assertEquals(mainActivity, packages.getLeanbackLaunchIntentForPackage(app.packageName)?.component?.className)
    }

    @Test
    fun aSecondWayInFindsTheOpenScreen() {
        // A TV's home screen and an installer open the app with different intents. Without this the second one would
        // put another copy of the app on top of the first.
        val activity = packages.getActivityInfo(packages.getLaunchIntentForPackage(app.packageName)!!.component!!, 0)

        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, activity.launchMode)
    }

    @Test
    fun theNotificationOpensTheOneActivityOnATvToo() {
        startOnATv()
        val service = Robolectric.buildService(PlaybackService::class.java).create()

        val opens = service.get().onGetSession(anyController())!!.sessionActivity!!

        assertEquals(mainActivity, shadowOf(opens).savedIntent.component?.className)
        // The plain launch intent, the same on every device.
        assertEquals(setOf(Intent.CATEGORY_LAUNCHER), shadowOf(opens).savedIntent.categories)
        service.destroy()
    }

    private fun anyController() =
        MediaSession.ControllerInfo.createTestOnlyControllerInfo(
            app.packageName,
            0,
            Process.myUid(),
            MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION,
            0,
            true,
            Bundle.EMPTY,
            false,
        )

    @Test
    fun theProcessThatRestartsTheAppStartsNothingOfItsOwn() {
        stopKoin()
        val restarter =
            ActivityManager.RunningAppProcessInfo(
                "${app.packageName}:phoenix",
                Process.myPid(),
                arrayOf(app.packageName),
            )
        shadowOf(app.getSystemService(ActivityManager::class.java)).setProcesses(listOf(restarter))

        app.onCreate()

        assertNull(KoinPlatformTools.defaultContext().getOrNull())
    }

    @Test
    fun aTvHasABannerToShow() {
        assertNotEquals(0, app.applicationInfo.banner)
    }

    @Test
    fun nothingOnlySomeDevicesHaveIsRequired() {
        val features = packages.getPackageInfo(app.packageName, PackageManager.GET_CONFIGURATIONS).reqFeatures!!
        listOf(PackageManager.FEATURE_TOUCHSCREEN, PackageManager.FEATURE_LEANBACK).forEach { name ->
            val feature = features.single { it.name == name }
            assertEquals(name, 0, feature.flags and FeatureInfo.FLAG_REQUIRED)
        }
    }
}
