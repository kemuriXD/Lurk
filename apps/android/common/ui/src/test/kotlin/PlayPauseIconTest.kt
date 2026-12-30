package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** Ten pixels to each of the 44 parts the icon is drawn in. */
private const val SIZE = 440

private fun Bitmap.ink(
    x: Int,
    y: Int,
) = android.graphics.Color.alpha(getPixel(x, y)) > 127

/** The stretches of ink along one line. */
private fun runs(
    length: Int,
    ink: (Int) -> Boolean,
): List<IntRange> {
    val edges = (0..length).filter { (it < length && ink(it)) != (it > 0 && ink(it - 1)) }
    return edges.chunked(2) { (from, to) -> from until to }
}

private fun Bitmap.row(y: Int) = runs(width) { ink(it, y) }

@Composable
private fun Icon(playing: Boolean) =
    Box(Modifier.testTag("icon").background(Color.Black)) { PlayPauseIcon(playing, SIZE.dp, Color.White) }

private fun Bitmap.column(x: Int) = runs(height) { ink(x, it) }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w500dp-h500dp-mdpi")
class PlayPauseIconTest {
    @get:Rule
    val compose = createComposeRule()

    private fun drawn(progress: Float): Bitmap =
        Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawPath(playPausePath(progress, SIZE.toFloat()).asAndroidPath(), Paint())
        }

    private fun assertNear(
        expected: IntRange,
        actual: IntRange,
    ) = assertTrue(
        "$expected, was $actual",
        abs(expected.first - actual.first) <= 2 && abs(expected.last - actual.last) <= 2,
    )

    @Test
    fun isTwoBarsWhilePlaying() {
        val bars = drawn(0f)

        val (left, right) = bars.row(SIZE / 2)
        assertNear(130..195, left)
        assertNear(244..309, right)
        assertNear(110..329, bars.column(160).single())
        assertNear(110..329, bars.column(280).single())
        assertFalse("the corners are round", bars.ink(131, 111) || bars.ink(308, 328))
    }

    @Test
    fun isATriangleWhilePaused() {
        val triangle = drawn(1f)

        assertNear(147..325, triangle.row(SIZE / 2).single())
        assertNear(110..329, triangle.column(152).single())
        // In one piece, and narrower with every step to the right.
        val heights = (152..320).map { triangle.column(it).single().count() }
        assertTrue(heights.toString(), heights.zipWithNext().all { (a, b) -> b <= a })
        assertFalse(triangle.ink(148, 111))
    }

    @Test
    fun halfwayIsBothHalvesOnTheirWay() {
        val half = drawn(0.5f)

        // The gap has nearly closed, and the right half has begun to point.
        val (before, after) = half.row(SIZE / 2)
        assertTrue("$before, then $after", after.first - before.last in 10..25)
        val left = half.column(160).single().count()
        val right = half.column(300).single().count()
        assertTrue("$left, then $right", left in 200..220 && right in 100..190)
    }

    private var playing by mutableStateOf(true)

    private fun show() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Icon(playing) }
        compose.mainClock.advanceTimeBy(500)
    }

    /** How far the ink of the left half begins from the edge: 130 as a bar, 147 as the triangle. */
    private fun leftEdge(): Int {
        val icon = compose.onNodeWithTag("icon").captureToImage().asAndroidBitmap()
        return (0 until SIZE).first { android.graphics.Color.red(icon.getPixel(it, SIZE / 2)) > 127 }
    }

    private fun turn(to: Boolean) {
        compose.runOnUiThread { playing = to }
        compose.waitForIdle()
    }

    @Test
    fun turnsWithin200Milliseconds() {
        show()
        turn(false)
        compose.mainClock.advanceTimeBy(100)
        assertTrue("${leftEdge()}", leftEdge() in 133..144)
        compose.mainClock.advanceTimeBy(132)
        assertEquals(147, leftEdge())
    }

    @Test
    fun aPressHalfwayTurnsItRound() {
        show()
        turn(false)
        compose.mainClock.advanceTimeBy(112)
        val halfway = leftEdge()
        assertTrue("$halfway", halfway in 133..144)

        turn(true)
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        assertTrue("$halfway, then ${leftEdge()}", leftEdge() in halfway - 3..halfway + 1)

        compose.mainClock.advanceTimeBy(200)
        assertEquals(130, leftEdge())
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w500dp-h500dp-mdpi")
class PlayPauseIconStillTest {
    @get:Rule
    val compose = createComposeRule(StillMotion)

    @Test
    fun swapsAtOnceWithLessMotion() {
        var playing by mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent { Icon(playing) }
        compose.mainClock.advanceTimeBy(100)

        compose.runOnUiThread { playing = false }
        compose.waitForIdle()
        repeat(3) { compose.mainClock.advanceTimeByFrame() }

        val icon = compose.onNodeWithTag("icon").captureToImage().asAndroidBitmap()
        assertEquals(147, (0 until SIZE).first { android.graphics.Color.red(icon.getPixel(it, SIZE / 2)) > 127 })
    }
}
