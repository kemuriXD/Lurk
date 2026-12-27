package io.github.kemurixd.lurk.android.common.ui.video

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The one picture under the pages, seen through the hole they leave for it. Here it is a red box. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp-mdpi")
class VideoUnderPagesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var top by mutableStateOf(50.dp)
    private var width by mutableStateOf(400.dp)
    private var hole by mutableStateOf(true)
    private var made = 0

    private fun show() {
        compose.setContent {
            val place = rememberVideoPlace()
            VideoUnderPages(
                place,
                video = {
                    SideEffect { made++ }
                    Box(Modifier.fillMaxSize().background(Color.Red).testTag("video"))
                },
            ) {
                Box(Modifier.fillMaxSize().background(Color.Blue)) {
                    if (hole) {
                        Box(
                            Modifier
                                .offset(y = top)
                                .size(width, width * 9 / 16)
                                .testTag("hole")
                                .videoHole(place),
                        ) {
                            Box(Modifier.size(20.dp).background(Color.Green))
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun page(): Bitmap {
        lateinit var page: Bitmap
        compose.runOnIdle {
            page =
                compose.activity.window.decorView
                    .drawToBitmap()
        }
        return page
    }

    private fun boundsOf(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()

    private fun assertVideoAt(
        top: Dp,
        width: Dp,
    ) {
        val video = boundsOf("video")
        assertEquals(boundsOf("hole"), video)
        assertEquals(top, video.top)
        assertEquals(width, video.right - video.left)
    }

    @Test
    fun thePictureLiesExactlyInTheHole() {
        show()

        assertVideoAt(top = 50.dp, width = 400.dp)
    }

    @Test
    fun itMovesWithTheHoleInTheSameFrameAndIsNotMadeAgain() {
        show()
        compose.mainClock.autoAdvance = false

        compose.runOnUiThread {
            top = 0.dp
            width = 200.dp
        }
        // Never apart, in none of the frames until the change is there and one more.
        repeat(3) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals(boundsOf("hole"), boundsOf("video"))
        }

        assertVideoAt(top = 0.dp, width = 200.dp)
        assertEquals(1, made)
    }

    @Test
    fun thePagesHideItExceptInTheHoleAndDrawOverIt() {
        show()

        val page = page()
        // The hole goes through to whatever is behind the window, which for a real picture is its own surface.
        assertEquals(0, page.getPixel(200, 150))
        assertEquals(Color.Green.toArgb(), page.getPixel(10, 60))
        assertEquals(Color.Blue.toArgb(), page.getPixel(200, 400))
    }

    @Test
    fun withoutAHoleThePagesCoverIt() {
        show()
        compose.runOnIdle { hole = false }

        assertEquals(Color.Blue.toArgb(), page().getPixel(200, 150))
        assertEquals(1, made)
    }
}
