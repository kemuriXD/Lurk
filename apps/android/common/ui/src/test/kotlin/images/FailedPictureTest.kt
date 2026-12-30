package io.github.kemurixd.lurk.android.common.ui.images

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** On Android 9, since the newer decoder can't read files from the disk in tests. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28], application = Application::class)
class FailedPictureTest {
    private val server = MockWebServer()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun picture(): Buffer {
        val picture = Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888)
        return Buffer().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it.outputStream()) }
    }

    /** A stream that has just begun has no preview yet. Its address stays the same once there is one. */
    @Test
    fun aPictureThatWasMissingIsAskedForAgain() {
        server.enqueue(MockResponse.Builder().code(404).build())
        server.enqueue(MockResponse.Builder().body(picture()).build())
        val loader = lurkImageLoader(context)
        val request = ImageRequest.Builder(context).data(server.url("/preview.png").toString()).build()

        val (first, second) = runBlocking { loader.execute(request) to loader.execute(request) }

        assertTrue("$first", first is ErrorResult)
        assertEquals("$second", 2, server.requestCount)
        assertTrue("$second", second is SuccessResult)
    }
}
