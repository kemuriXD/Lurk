package io.github.kemurixd.lurk.android.common.ui.images

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.ImageLoader
import coil3.compose.AsyncImagePainter
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import coil3.decode.DataSource
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class PreviewTest {
    @get:Rule
    val compose = createComposeRule()

    private var url by mutableStateOf("first")

    /** Answers at once with a white picture that has come [from] somewhere. */
    private class Answers(
        private val from: DataSource,
    ) : AsyncImagePreviewHandler {
        override suspend fun handle(
            imageLoader: ImageLoader,
            request: ImageRequest,
        ): AsyncImagePainter.State =
            AsyncImagePainter.State.Success(
                ColorPainter(Color.White),
                SuccessResult(ColorImage(Color.White.toArgb()), request, from),
            )
    }

    private fun show(
        from: DataSource,
        fadesIn: Boolean = true,
    ) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides Answers(from),
            ) {
                Box(Modifier.background(Color.Black)) {
                    Preview(url, "channel", Modifier.size(40.dp), fadesIn = fadesIn)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun white(): Float =
        compose
            .onRoot()
            .captureToImage()
            .asAndroidBitmap()
            .getColor(10, 10)
            .red()

    @Test
    fun inAListAPictureFadesInOverTheGreyShape() {
        show(DataSource.NETWORK)
        compose.mainClock.advanceTimeBy(80)
        val onItsWay = white()
        assertTrue("$onItsWay", onItsWay in 0.05f..0.95f)
        compose.mainClock.advanceTimeBy(150)
        assertEquals(1f, white(), 0.01f)

        // The next picture of the same channel takes its place without going dark.
        compose.runOnUiThread { url = "second" }
        compose.waitForIdle()
        repeat(6) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals(1f, white(), 0.01f)
        }
    }

    @Test
    fun whatIsAtHandIsThereAtOnce() {
        show(DataSource.MEMORY_CACHE)
        compose.mainClock.advanceTimeByFrame()
        assertEquals(1f, white(), 0.01f)
    }

    @Test
    fun elsewhereNothingFades() {
        show(DataSource.NETWORK, fadesIn = false)
        compose.mainClock.advanceTimeByFrame()
        assertEquals(1f, white(), 0.01f)
    }
}
