package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.app.Application
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PictureFilesTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val server = MockWebServer()
    private val picture = ByteArray(1_000) { it.toByte() }

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun load(files: PictureFiles): ByteArray? = runBlocking { files.load(server.url("/1/2x.webp").toString()) }

    private fun answer(
        code: Int = 200,
        caching: String = "no-store",
    ) = server.enqueue(
        MockResponse
            .Builder()
            .code(code)
            .addHeader("Cache-Control", caching)
            .body(Buffer().write(picture))
            .build(),
    )

    @Test
    fun `a file is kept whatever the service says, because it never changes`() {
        answer()
        assertArrayEquals(picture, load(PictureFiles(folder.root, mostOnDisk = 1_000_000)))

        // The app has been started again.
        assertArrayEquals(picture, load(PictureFiles(folder.root, mostOnDisk = 1_000_000)))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `an error is no picture and isn't kept`() {
        answer(code = 404)
        answer()
        val files = PictureFiles(folder.root, mostOnDisk = 1_000_000)

        assertNull(load(files))
        assertArrayEquals(picture, load(files))
    }

    @Test
    fun `one that is far too large is given up`() {
        answer()

        assertNull(load(PictureFiles(folder.root, mostOnDisk = 1_000_000, mostBytes = 999)))
    }

    @Test
    fun `an address that is none gives nothing`() {
        assertNull(runBlocking { PictureFiles(folder.root, mostOnDisk = 1_000_000).load("not an address") })
    }
}
