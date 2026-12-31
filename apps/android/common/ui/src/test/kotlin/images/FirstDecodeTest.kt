package io.github.kemurixd.lurk.android.common.ui.images

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import coil3.EventListener
import coil3.ImageLoader
import coil3.decode.Decoder
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 35], application = Application::class)
class FirstDecodeTest {
    private val decodes = AtomicInteger()

    private val counting =
        object : EventListener() {
            override fun decodeStart(
                request: ImageRequest,
                decoder: Decoder,
                options: Options,
            ) {
                decodes.incrementAndGet()
            }
        }

    private fun loader(first: FirstDecode): ImageLoader =
        lurkImageLoader(ApplicationProvider.getApplicationContext(), first)
            .newBuilder()
            .eventListener(counting)
            .build()

    /** Each in another colour, so that none is answered from memory. */
    private fun picture(number: Int): ImageRequest {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(number, 0, 0))
        val file = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, file)
        return ImageRequest
            .Builder(ApplicationProvider.getApplicationContext<Application>())
            .data(file.toByteArray())
            .build()
    }

    @Test
    fun noPictureIsDecodedBeforeTheFirstOneIsThrough() =
        runBlocking {
            val hold = CountDownLatch(1)
            val firsts = AtomicInteger()
            val loader =
                loader(
                    FirstDecode {
                        firsts.incrementAndGet()
                        hold.await()
                    },
                )
            val answers = List(12) { async(Dispatchers.Default) { loader.execute(picture(it)) } }
            withTimeout(5_000) { while (firsts.get() == 0) delay(5) }
            delay(300)
            assertEquals(1, firsts.get())
            assertEquals(0, decodes.get())

            hold.countDown()
            assertTrue(answers.awaitAll().all { it is SuccessResult })
            assertEquals(12, decodes.get())
            loader.execute(picture(20))
            assertEquals("it happens once", 1, firsts.get())
        }

    @Test
    fun aFirstOneThatFailsHoldsNobodyUp() =
        runBlocking {
            val firsts = AtomicInteger()
            val loader =
                loader(
                    FirstDecode {
                        firsts.incrementAndGet()
                        error("no such picture")
                    },
                )
            repeat(2) { assertTrue(loader.execute(picture(it)) is SuccessResult) }
            assertEquals(1, firsts.get())
        }

    /** A card that goes off the screen takes its request with it. */
    @Test
    fun whoeverStartedItMayLeave() =
        runBlocking {
            val hold = CountDownLatch(1)
            val firsts = AtomicInteger()
            val first =
                FirstDecode {
                    firsts.incrementAndGet()
                    hold.await()
                }
            val gone = launch(Dispatchers.Default) { first.await() }
            withTimeout(5_000) { while (firsts.get() == 0) delay(5) }
            gone.cancel()
            val next = async(Dispatchers.Default) { loader(first).execute(picture(1)) }
            delay(100)
            assertEquals(0, decodes.get())
            hold.countDown()
            gone.cancelAndJoin()
            assertTrue(next.await() is SuccessResult)
            assertEquals(1, firsts.get())
        }

    @Test
    fun theBuiltInPicturesAreDecodedWholeAndScaled() {
        val sizes = tinyPictures.flatMap { file -> listOf(1, 2).map { decodeTiny(file, it)?.width } }
        assertEquals(listOf(16, 8, 16, 8, 16, 8), sizes)
    }
}
