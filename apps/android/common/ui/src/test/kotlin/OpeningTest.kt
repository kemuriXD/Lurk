package io.github.kemurixd.lurk.android.common.ui

import android.app.ActivityManager
import android.app.Application
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.max
import kotlin.math.min
import android.graphics.Color as AndroidColor

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class OpeningTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Robolectric reports no memory at all, which would count as a slow device. */
    @Before
    fun aUsualDevice() = totalMemory(4 * GIGABYTE)

    @Composable
    private fun Content(
        raise: Dp = 0.dp,
        onEnd: () -> Unit = {},
    ) {
        LurkTheme { WithOpening(raise = raise, onEnd = onEnd) { Text("the lists") } }
    }

    @Test
    fun theOpeningCoversThePagesUntilItsEndAndTheyLoadUnderItFromTheStart() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Content() }
        compose.mainClock.advanceTimeByFrame()

        compose.onNodeWithTag(OpeningTags.OPENING).assertExists()
        compose.onNodeWithText("the lists").assertExists()

        compose.mainClock.advanceTimeBy(1_400)
        compose.onNodeWithTag(OpeningTags.OPENING).assertExists()

        compose.mainClock.advanceTimeBy(150)
        compose.onNodeWithTag(OpeningTags.OPENING).assertDoesNotExist()
    }

    @Test
    fun itDoesNotPlayAgainAfterARotation() {
        val screen = StateRestorationTester(compose)
        screen.setContent { Content() }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        screen.emulateSavedInstanceStateRestore()
        compose.mainClock.advanceTimeByFrame()

        compose.onNodeWithTag(OpeningTags.OPENING).assertDoesNotExist()
        compose.onNodeWithText("the lists").assertExists()
    }

    @Test
    fun itStartsOnAnEmptyScreen() {
        assertTrue(screenAt(0).all { it == BACKGROUND })
    }

    @Test
    fun theLogoStandsInTheMiddle() {
        val middle = lettersMiddle(screenAt(EYE_OPEN))

        assertEquals(HEIGHT / 2f, middle, 1f)
    }

    @Test
    fun aRaisedLogoIsThatMuchHigher() {
        val middle = lettersMiddle(screenAt(EYE_OPEN, raise = 32.dp))

        assertEquals(HEIGHT / 2f - 32 * DENSITY, middle, 1f)
    }

    @Test
    fun nothingOfThePagesIsSeenUntilTheLogoIsDark() {
        startOverAPage()
        // The frames of the widening pupil, up to the last one before the fade.
        moveTo(960)
        repeat(17) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals("frame $it", 0f, pixels().maxOf(::pageIn), 0.02f)
        }
    }

    @Test
    fun thePagesFadeInThroughThePupil() {
        startOverAPage()
        moveTo(1_296)

        val screen = pixels()
        assertEquals((1_296 - 1_245) / 120f, screen.maxOf(::pageIn), 0.02f)
        assertEquals(BACKGROUND, screen.first())
    }

    @Test
    fun afterTheFadeThePagesAreThereInFullInsideThePupilAndEverywhereAtTheEnd() {
        startOverAPage()
        moveTo(1_376)
        val screen = pixels()
        assertTrue(screen.any { it == PAGE })
        assertEquals(BACKGROUND, screen.first())

        compose.mainClock.advanceTimeBy(160)
        assertTrue(pixels().all { it == PAGE })
    }

    /** At the first moment of the movement. */
    private fun startOverAPage() {
        screenAt(0)
        repeat(FRAMES_BEFORE - 1) { compose.mainClock.advanceTimeByFrame() }
    }

    /** From the first moment of the movement. */
    private fun moveTo(millis: Long) = compose.mainClock.advanceTimeBy(millis)

    /** How much of the page's colour is in [pixel]. The logo and its background have none of it. */
    private fun pageIn(pixel: Int): Float {
        val green = AndroidColor.green(pixel)
        return max(0, min(AndroidColor.red(pixel), AndroidColor.blue(pixel)) - green) / 255f
    }

    @Test
    fun nothingCanBePressedBeforeTheEnd() {
        var presses = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            WithOpening { Box(Modifier.fillMaxSize().testTag("page").clickable { presses++ }) }
        }
        compose.mainClock.advanceTimeBy(1_400)
        compose.onNodeWithTag("page").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(16)
        assertEquals(0, presses)

        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithTag("page").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(200)
        assertEquals(1, presses)
    }

    @Test
    fun nothingIsComposedAgainWhileItPlays() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Content() }
        compose.mainClock.advanceTimeBy(100)
        val before = changes()

        compose.mainClock.advanceTimeBy(1_200)

        compose.onNodeWithTag(OpeningTags.OPENING).assertExists()
        assertEquals(before, changes())
    }

    private fun changes() = Recomposer.runningRecomposers.value.sumOf { it.changeCount }

    private fun screenAt(
        millis: Long,
        raise: Dp = 0.dp,
    ): IntArray {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LurkTheme { WithOpening(raise = raise) { Box(Modifier.fillMaxSize().background(Color(PAGE))) } }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(millis)
        return pixels()
    }

    private fun pixels(): IntArray {
        val view = compose.activity.window.decorView
        val picture = view.drawToBitmap()
        return IntArray(picture.width * picture.height).also {
            picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height)
        }
    }

    /** Halfway between the top of the letter and its foot, in pixels. */
    private fun lettersMiddle(screen: IntArray): Float {
        val rows = screen.indices.filter { screen[it] == LETTER }.map { it / WIDTH }
        return (rows.min() + rows.max() + 1) / 2f
    }

    @Test
    fun itTellsWhenThePagesCanBeSeenAlsoWhenItHasPlayedBefore() {
        var ends = 0
        val screen = StateRestorationTester(compose)
        compose.mainClock.autoAdvance = false
        screen.setContent { Content(onEnd = { ends++ }) }
        compose.mainClock.advanceTimeBy(1_400)
        assertEquals(0, ends)

        compose.mainClock.advanceTimeBy(200)
        assertEquals(1, ends)

        compose.mainClock.autoAdvance = true
        screen.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertEquals(2, ends)
    }

    @Test
    fun withAnimationsOffTheFinishedLogoStandsStillForAMoment() {
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)

        assertTheFinishedLogoStandsStill()
    }

    @Test
    fun onAFireTvTheLogoStandsStill() {
        val packages = ApplicationProvider.getApplicationContext<Application>().packageManager
        shadowOf(packages).setSystemFeature("amazon.hardware.fire_tv", true)

        assertTheFinishedLogoStandsStill()
    }

    @Test
    fun onADeviceLowOnMemoryTheLogoStandsStill() {
        shadowOf(activityManager()).setIsLowRamDevice(true)

        assertTheFinishedLogoStandsStill()
    }

    @Test
    fun withUnderOneAndAHalfGigabytesTheLogoStandsStill() {
        totalMemory(3 * GIGABYTE / 2 - 1)

        assertTheFinishedLogoStandsStill()
    }

    @Test
    fun withOneAndAHalfGigabytesTheOpeningMoves() {
        totalMemory(3 * GIGABYTE / 2)

        assertTrue(screenAt(0).all { it == BACKGROUND })
    }

    private fun activityManager() =
        ApplicationProvider.getApplicationContext<Application>().getSystemService(ActivityManager::class.java)

    private fun totalMemory(bytes: Long) =
        shadowOf(activityManager()).setMemoryInfo(ActivityManager.MemoryInfo().apply { totalMem = bytes })

    private fun assertTheFinishedLogoStandsStill() {
        val first = screenAt(0)
        assertTrue(first.any { it == LETTER })
        assertTrue(first.any { it == FACE })

        compose.mainClock.advanceTimeBy(400)
        assertArrayEquals(first, pixels())

        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithTag(OpeningTags.OPENING).assertDoesNotExist()
        assertTrue(pixels().all { it == PAGE })
    }

    private companion object {
        /** The logo is finished, looks at the viewer, and its pupil is about to open. */
        const val EYE_OPEN = 944L

        /** How many frames pass before the movement starts. */
        const val FRAMES_BEFORE = 3
        const val DENSITY = 2
        const val GIGABYTE = 1024L * 1024 * 1024
        const val WIDTH = 412 * DENSITY
        const val HEIGHT = 915 * DENSITY
        const val PAGE = 0xFFFF00FF.toInt()
        const val BACKGROUND = 0xFF0E0F11.toInt()
        const val LETTER = 0xFFF4F5F7.toInt()
        const val FACE = 0xFF4FD1DE.toInt()
    }
}
