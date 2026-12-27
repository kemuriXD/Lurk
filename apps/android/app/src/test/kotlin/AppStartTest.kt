package io.github.kemurixd.lurk.android.app

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Looper
import android.os.Process
import android.util.TypedValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.view.drawToBitmap
import androidx.media3.session.MediaSession
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.app.player.PlaybackService
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.browse.RefreshStyle
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.testStream
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import org.koin.mp.KoinPlatformTools
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.hypot
import androidx.core.splashscreen.R as SplashR
import io.github.kemurixd.lurk.android.common.ui.R as UiR

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AppStartTest {
    private companion object {
        const val SYSTEM_PICTURE = 288
    }

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val packages = app.packageManager
    private val mainActivity = MainActivity::class.java.name

    private val twitch = FakeStreamingPlatform(Platform.TWITCH)
    private val kick = FakeStreamingPlatform(Platform.KICK)

    @Before
    fun useMadeUpServices() {
        // Nothing here may ask the real ones.
        twitch.topLive = { Outcome.Success(Page(listOf(testStream(Platform.TWITCH, displayName = "Mossback")), null)) }
        loadKoinModules(module { single<List<StreamingPlatform>> { listOf(twitch, kick) } })
    }

    @After
    fun tearDown() = stopKoin()

    /** Starts the app over on a device that has just become a TV: the test's own start came before it could say so. */
    private fun startOnATv() {
        stopKoin()
        shadowOf(packages).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
        app.onCreate()
        useMadeUpServices()
    }

    /** [across] is where, from the left edge as a share of the width, halfway down. */
    private fun assertDarkPage(across: Float) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                shadowOf(Looper.getMainLooper()).idle()
                val page = it.window.decorView.drawToBitmap()
                val x = (page.width * across).toInt()
                assertEquals(Tokens.dark.background.toArgb(), page.getPixel(x, page.height / 2))
            }
        }
    }

    // In the margin, which is bare both during the opening and beside the list.
    @Test
    fun aPhoneStartsOnADarkPage() = assertDarkPage(across = 0.02f)

    @Test
    fun aPhoneAsksForTheListsAsItOpensAndShowsThem() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil { compose.onAllNodesWithContentDescription("Mossback", substring = true).isShown() }
        }
        assertEquals(1, twitch.topLiveCalls)
        assertEquals(1, kick.topLiveCalls)
    }

    private fun SemanticsNodeInteractionCollection.isShown() = fetchSemanticsNodes().isNotEmpty()

    @Test
    fun thePhoneOpensWithTheSystemPictureAndThenTheAppsOwnLook() {
        val theme = app.resources.newTheme()
        theme.applyStyle(packages.getActivityInfo(activityName(), 0).themeResource, true)
        val value = TypedValue()

        assertTrue(theme.resolveAttribute(SplashR.attr.windowSplashScreenAnimatedIcon, value, true))
        assertEquals(R.drawable.splash_logo, value.resourceId)
        assertTrue(theme.resolveAttribute(SplashR.attr.postSplashScreenTheme, value, true))
        assertEquals(UiR.style.Theme_Lurk, value.resourceId)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun aTvHasNoPictureOfThePhonesToOpenWith() {
        val theme = app.resources.newTheme()
        theme.applyStyle(packages.getActivityInfo(activityName(), 0).themeResource, true)

        assertFalse(theme.resolveAttribute(SplashR.attr.windowSplashScreenAnimatedIcon, TypedValue(), true))
    }

    private fun activityName() = ComponentName(app, MainActivity::class.java)

    @Test
    fun theSystemPictureHasTheLogoWhereTheOpeningHasIt() {
        // The system draws its picture 288 across, in the middle of the screen; here one pixel stands for one of those.
        val picture = Bitmap.createBitmap(SYSTEM_PICTURE, SYSTEM_PICTURE, Bitmap.Config.ARGB_8888)
        app.getDrawable(R.drawable.splash_logo)!!.apply {
            setBounds(0, 0, SYSTEM_PICTURE, SYSTEM_PICTURE)
            draw(Canvas(picture))
        }
        val drawn =
            (0 until SYSTEM_PICTURE).flatMap { x ->
                (0 until SYSTEM_PICTURE).filter { y -> picture.getPixel(x, y) ushr 24 > 127 }.map { y -> x to y }
            }

        // The system cuts off whatever lies outside a circle two thirds as wide as its picture.
        val farthest = drawn.maxOf { (x, y) -> hypot(x + 0.5f - SYSTEM_PICTURE / 2, y + 0.5f - SYSTEM_PICTURE / 2) }
        assertTrue("reaches $farthest from the middle", farthest <= SYSTEM_PICTURE / 3f)

        // The opening draws the letter from 51 left to 51 right of the middle, and from 88 above it to 31 below.
        val middle = SYSTEM_PICTURE / 2
        assertEquals(-51f, drawn.minOf { it.first } - middle + 0f, 1.5f)
        assertEquals(51f, drawn.maxOf { it.first } + 1 - middle + 0f, 1.5f)
        assertEquals(-88f, drawn.minOf { it.second } - middle + 0f, 1.5f)
        assertEquals(31f, drawn.maxOf { it.second } + 1 - middle + 0f, 1.5f)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun aTvStartsOnADarkPage() {
        startOnATv()
        assertDarkPage(across = 0.02f)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun aTvAsksForTheListsAsItOpensAndTheFirstChannelGetsTheFocus() {
        startOnATv()
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil { compose.onAllNodesWithContentDescription("Mossback", substring = true).isShown() }
            compose.onNodeWithContentDescription("Mossback", substring = true).assertIsFocused()
        }
        assertEquals(1, twitch.topLiveCalls)
        assertEquals(1, kick.topLiveCalls)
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
