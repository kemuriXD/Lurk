package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceUtil
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.playback.PlaylistFetcher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MASTER = "https://usher.example.net/api/channel/hls/streamer1.m3u8?token=secret&sig=abc123"
private const val SEGMENT = "https://video-edge.example.net/v1/segment/xyz.ts"
private const val PLAYLIST = "#EXTM3U\n#EXT-X-TARGETDURATION:2\n"

/** Answers every fetch with [result], after [gate] when one is set. */
private class FakeFetcher(
    var result: Outcome<String> = Outcome.Success(PLAYLIST),
) : PlaylistFetcher {
    val calls = mutableListOf<String>()
    var block = false
    val started = CountDownLatch(1)
    val cancelled = CompletableDeferred<Unit>()

    override suspend fun fetch(url: String): Outcome<String> {
        synchronized(calls) { calls += url }
        started.countDown()
        if (block) {
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }
        return result
    }
}

/** Records every [DataSpec] it is opened with and serves no bytes. */
private class RecordingHttp : DataSource.Factory {
    val opened = mutableListOf<DataSpec>()

    override fun createDataSource(): DataSource =
        object : DataSource {
            private var uri: Uri? = null

            override fun addTransferListener(transferListener: TransferListener) = Unit

            override fun open(dataSpec: DataSpec): Long {
                opened += dataSpec
                uri = dataSpec.uri
                return 0
            }

            override fun read(
                buffer: ByteArray,
                offset: Int,
                length: Int,
            ): Int = C.RESULT_END_OF_INPUT

            override fun getUri(): Uri? = uri

            override fun close() {
                uri = null
            }
        }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlayerDataSourceFactoryTest {
    private val fetcher = FakeFetcher()
    private val http = RecordingHttp()
    private val current = CurrentSession().apply { fetcher = this@PlayerDataSourceFactoryTest.fetcher }
    private val factory = PlayerDataSourceFactory(current, http)

    private fun spec(url: String) = DataSpec(Uri.parse(url))

    @Test
    fun manifestLoadsGoThroughSession() {
        val source = factory.createDataSource(C.DATA_TYPE_MANIFEST)

        source.open(spec(MASTER))
        val text = DataSourceUtil.readToEnd(source).decodeToString()
        source.close()

        assertEquals(PLAYLIST, text)
        assertEquals(listOf(MASTER), fetcher.calls)
        assertTrue(http.opened.isEmpty())
    }

    @Test
    fun manifestKeepsItsUriForRelativeLinks() {
        val source = factory.createDataSource(C.DATA_TYPE_MANIFEST)

        source.open(spec(MASTER))

        assertEquals(Uri.parse(MASTER), source.uri)
        source.close()
    }

    @Test
    fun segmentsNeverReachSession() {
        for (type in listOf(C.DATA_TYPE_MEDIA, C.DATA_TYPE_MEDIA_INITIALIZATION, C.DATA_TYPE_DRM)) {
            val source = factory.createDataSource(type)
            source.open(spec(SEGMENT))
            source.close()
        }

        assertTrue(fetcher.calls.isEmpty())
        assertEquals(3, http.opened.size)
    }

    @Test
    fun grantHeadersOnSegments() {
        current.headers = mapOf("Origin" to "https://player.example.net", "Referer" to "https://player.example.net/")
        val source = factory.createDataSource(C.DATA_TYPE_MEDIA)

        source.open(spec(SEGMENT))
        source.close()

        val headers = http.opened.single().httpRequestHeaders
        assertEquals("https://player.example.net", headers["Origin"])
        assertEquals("https://player.example.net/", headers["Referer"])
    }

    @Test
    fun fetchFailure403MapsToResponseCode() {
        fetcher.result = Outcome.Failure(LurkError.Http(403))
        val source = factory.createDataSource(C.DATA_TYPE_MANIFEST)

        val e = assertFailsWith<HttpDataSource.InvalidResponseCodeException> { source.open(spec(MASTER)) }

        assertEquals(403, e.responseCode)
    }

    @Test
    fun dataSourceNeverLogsQuery() {
        val failures = listOf(LurkError.Http(403), LurkError.Http(500), LurkError.Offline, LurkError.Timeout)
        for (error in failures) {
            fetcher.result = Outcome.Failure(error)
            val source = factory.createDataSource(C.DATA_TYPE_MANIFEST)

            val e = assertFailsWith<IOException> { source.open(spec(MASTER)) }

            val text = generateSequence<Throwable>(e) { it.cause }.joinToString { "$it ${it.message}" }
            assertNull(playlistMarkerIn(text), text)
        }
    }

    @Test
    fun noSessionFailsWithoutUrl() {
        current.fetcher = null
        val source = factory.createDataSource(C.DATA_TYPE_MANIFEST)

        val e = assertFailsWith<IOException> { source.open(spec(MASTER)) }

        assertNull(playlistMarkerIn(e.toString()), e.toString())
    }

    @Test
    fun closeCancelsBlockedFetch() {
        fetcher.block = true
        val source = factory.createDataSource(C.DATA_TYPE_MANIFEST)
        val failure = AtomicReference<Throwable?>()
        val loader =
            thread {
                try {
                    source.open(spec(MASTER))
                } catch (e: IOException) {
                    failure.set(e)
                }
            }
        assertTrue(fetcher.started.await(5, TimeUnit.SECONDS))

        source.close()
        loader.join(5_000)

        assertFalse(loader.isAlive)
        assertIs<IOException>(failure.get())
        // The fetch runs on another thread, so its cancellation lands there shortly after.
        runBlocking { withTimeout(5_000) { fetcher.cancelled.await() } }
    }

    @Test
    fun loaderInterruptCancelsBlockedFetch() {
        // Media3's Loader cancels a load by interrupting its thread.
        fetcher.block = true
        val source = factory.createDataSource(C.DATA_TYPE_MANIFEST)
        val failure = AtomicReference<Throwable?>()
        val loader =
            thread {
                try {
                    source.open(spec(MASTER))
                } catch (e: IOException) {
                    failure.set(e)
                }
            }
        assertTrue(fetcher.started.await(5, TimeUnit.SECONDS))

        loader.interrupt()
        loader.join(5_000)

        assertFalse(loader.isAlive)
        assertIs<IOException>(failure.get())
        // The fetch runs on another thread, so its cancellation lands there shortly after.
        runBlocking { withTimeout(5_000) { fetcher.cancelled.await() } }
    }
}
