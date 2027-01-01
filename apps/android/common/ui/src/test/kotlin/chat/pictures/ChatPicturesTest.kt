package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.app.Application
import android.content.ComponentCallbacks2
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ChatPicturesTest {
    private val main = TestScope()
    private val asked = ArrayList<String>()
    private var answer: suspend (String) -> ByteArray? = { pictureFile("moving.webp") }
    private val seen = ArrayList<Sheet>()
    private val viewer = PictureViewer { _, sheet -> seen += sheet }

    private fun pictures(inMemory: Int = 1_000_000): ChatPictures {
        val dispatcher = StandardTestDispatcher(main.testScheduler)
        return ChatPictures(
            files = { url ->
                asked += url
                answer(url)
            },
            limits = PictureLimits(inMemory, SheetLimits(500_000, leastMillis = 20, onHardware = false)),
            decoding = dispatcher,
            scope = CoroutineScope(dispatcher),
            now = { main.testScheduler.currentTime },
        )
    }

    private fun key(number: Int) = PictureKey("https://pictures.invalid/$number", 42, 28, Look.MOVING)

    @Test
    fun `a picture comes once it is there, and from memory after that`() {
        val pictures = pictures()

        assertNull(pictures.watch(key(1), viewer))
        main.runCurrent()

        assertEquals(6, seen.single().frames)
        assertSame(seen[0], pictures.watch(key(1)) { _, _ -> error("It is at hand") })
        assertEquals(1, asked.size)
    }

    @Test
    fun `all who wait for the same one share it`() {
        val pictures = pictures()
        val others = ArrayList<Sheet>()

        pictures.watch(key(1), viewer)
        pictures.watch(key(1)) { _, sheet -> others += sheet }
        main.runCurrent()

        assertSame(seen.single(), others.single())
        assertEquals(1, asked.size)
    }

    @Test
    fun `nobody is told who has left`() {
        val pictures = pictures()

        pictures.watch(key(1), viewer)
        pictures.leave(key(1), viewer)
        main.runCurrent()

        assertEquals(0, seen.size)
        assertEquals("It is loaded for nobody", 0, asked.size)
    }

    @Test
    fun `one who stays still gets it after another has left`() {
        val pictures = pictures()
        val other = PictureViewer { _, _ -> error("It has left") }
        val file = CompletableDeferred<ByteArray?>()
        answer = { file.await() }

        pictures.watch(key(1), viewer)
        pictures.watch(key(1), other)
        main.runCurrent()
        pictures.leave(key(1), other)
        file.complete(pictureFile("moving.webp"))
        main.runCurrent()

        assertEquals(1, seen.size)
    }

    @Test
    fun `what was used longest ago goes first when memory is full`() {
        // Each takes about 30 KB.
        val pictures = pictures(inMemory = 80_000)

        listOf(1, 2).forEach { pictures.watch(key(it), viewer) }
        main.runCurrent()
        seen.clear()
        assertNotNull(pictures.watch(key(1), viewer))
        pictures.watch(key(3), viewer)
        main.runCurrent()

        assertTrue("${pictures.bytes}", pictures.bytes <= 80_000)
        assertNotNull(pictures.watch(key(1), viewer))
        assertNotNull(pictures.watch(key(3), viewer))
    }

    @Test
    fun `a broken file is not asked for again and again`() {
        val pictures = pictures()
        answer = { "<html>".toByteArray() }

        repeat(3) {
            pictures.watch(key(1), viewer)
            main.runCurrent()
        }
        assertEquals(1, asked.size)

        answer = { pictureFile("moving.webp") }
        main.advanceTimeBy(61_000)
        pictures.watch(key(1), viewer)
        main.runCurrent()
        assertEquals(1, seen.size)
    }

    @Test
    fun `an error while loading harms nothing else`() {
        val pictures = pictures()
        answer = { if (it.endsWith("1")) throw IOException("no network") else pictureFile("moving.webp") }

        pictures.watch(key(1), viewer)
        pictures.watch(key(2), viewer)
        main.runCurrent()

        assertEquals(1, seen.size)
    }

    @Test
    fun `it makes room when the system needs memory`() {
        val pictures = pictures()
        pictures.watch(key(1), viewer)
        main.runCurrent()

        pictures.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)

        assertEquals(0, pictures.bytes)
    }
}
