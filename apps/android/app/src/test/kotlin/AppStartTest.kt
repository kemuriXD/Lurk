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
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Looper
import android.os.Process
import android.util.Size
import android.util.TypedValue
import android.view.Display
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
import io.github.kemurixd.lurk.android.common.ui.OpeningTags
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
import org.robolectric.shadows.ShadowDisplayManager
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter.from
import kotlin.math.abs
import androidx.core.splashscreen.R as SplashR
import io.github.kemurixd.lurk.android.common.ui.R as UiR

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AppStartTest {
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

    /** A display that slows down in the middle of the opening holds its picture for some frames. */
    @Test
    fun aPhoneAsksForItsFastestFramesUntilTheOpeningIsOver() {
        aUsualDevice()
        severalRates()
        // Moved by hand: waiting for the end would be a race between the opening and the machine's own clock.
        compose.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(120f, scenario.askedRate())

            compose.mainClock.advanceTimeBy(1_400)
            compose.onNodeWithTag(OpeningTags.OPENING).assertExists()
            assertEquals(120f, scenario.askedRate())

            compose.mainClock.advanceTimeBy(300)
            compose.onNodeWithTag(OpeningTags.OPENING).assertDoesNotExist()
            assertEquals(0f, scenario.askedRate())
        }
    }

    /** Robolectric reports no memory at all, and the opening would stand still as on a slow device. */
    private fun aUsualDevice() =
        shadowOf(app.getSystemService(ActivityManager::class.java))
            .setMemoryInfo(ActivityManager.MemoryInfo().apply { totalMem = 4L * 1024 * 1024 * 1024 })

    // Another rate can turn a TV's picture black for a moment.
    @Test
    fun aTvIsLeftAtItsRate() {
        startOnATv()
        severalRates()
        ActivityScenario.launch(MainActivity::class.java).use { assertEquals(0f, it.askedRate()) }
    }

    /** The fastest one is only there at a lower resolution. */
    private fun severalRates() {
        val now = app.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).mode
        val whole = Size(now.physicalWidth, now.physicalHeight)
        ShadowDisplayManager.setSupportedModes(
            Display.DEFAULT_DISPLAY,
            now,
            mode(now.modeId + 1, whole, 120f),
            mode(now.modeId + 2, whole, 90f),
            mode(now.modeId + 3, Size(whole.width / 2, whole.height / 2), 144f),
        )
    }

    private fun mode(
        id: Int,
        size: Size,
        rate: Float,
    ): Display.Mode =
        ReflectionHelpers.callConstructor(
            Display.Mode::class.java,
            from(Int::class.java, id),
            from(Int::class.java, size.width),
            from(Int::class.java, size.height),
            from(Float::class.java, rate),
        )

    private fun ActivityScenario<MainActivity>.askedRate(): Float {
        var rate = -1f
        onActivity { rate = it.window.attributes.preferredRefreshRate }
        return rate
    }

    @Test
    fun aPhoneOpensOnAnEmptyScreen() = assertTheSystemsPictureIsEmpty()

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
    fun aTvOpensOnAnEmptyScreen() = assertTheSystemsPictureIsEmpty()

    // Android 8 to 11, where the library draws the picture.
    @Test
    @Config(sdk = [26])
    fun anOldPhoneOpensOnAnEmptyScreen() {
        val theme = startingTheme()
        val value = TypedValue()
        assertTrue(theme.resolveAttribute(android.R.attr.windowBackground, value, true))
        val picture = Bitmap.createBitmap(412, 915, Bitmap.Config.ARGB_8888)
        app.resources.getDrawable(value.resourceId, theme).apply {
            setBounds(0, 0, picture.width, picture.height)
            draw(Canvas(picture))
        }

        val pixels = IntArray(picture.width * picture.height)
        picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
        // The library draws a ring over it in the same colour, whose soft edge is one step off here and there.
        val background = Tokens.dark.background.toArgb()
        val off =
            pixels.toSet().maxOf { pixel ->
                listOf(Color::red, Color::green, Color::blue).maxOf { abs(it(pixel) - it(background)) }
            }
        assertTrue("$off away from the background", off <= 1)
    }

    private fun startingTheme() =
        app.resources.newTheme().apply {
            applyStyle(packages.getActivityInfo(ComponentName(app, MainActivity::class.java), 0).themeResource, true)
        }

    /** With none of the app's own the system would show the launcher icon, so there is one with nothing on it. */
    private fun assertTheSystemsPictureIsEmpty() {
        val theme = startingTheme()
        val value = TypedValue()

        assertTrue(theme.resolveAttribute(android.R.attr.windowSplashScreenAnimatedIcon, value, true))
        assertEquals(Color.TRANSPARENT, value.data)
        assertTrue(theme.resolveAttribute(android.R.attr.windowSplashScreenBackground, value, true))
        assertEquals(Tokens.dark.background.toArgb(), value.data)
        assertTrue(theme.resolveAttribute(SplashR.attr.postSplashScreenTheme, value, true))
        assertEquals(UiR.style.Theme_Lurk, value.resourceId)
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
