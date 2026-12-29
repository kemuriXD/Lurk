package io.github.kemurixd.lurk.android.common.ui.images

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class MissingPreviewInterceptorTest {
    private val server = MockWebServer()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun codeFor(
        path: String,
        hosts: Set<String> = setOf(server.hostName),
    ): Int {
        val client = OkHttpClient.Builder().addInterceptor(MissingPreviewInterceptor(hosts)).build()
        return client.newCall(Request.Builder().url(server.url(path)).build()).execute().use { it.code }
    }

    private fun redirectTo(path: String) {
        server.enqueue(
            MockResponse
                .Builder()
                .code(302)
                .addHeader("Location", path)
                .build(),
        )
        server.enqueue(
            MockResponse
                .Builder()
                .code(200)
                .body("picture")
                .build(),
        )
    }

    @Test
    fun aRedirectToTheGreyPictureCountsAsNoPicture() {
        redirectTo("/ttv-static/404_preview-320x180.jpg")

        assertEquals(404, codeFor("/previews-ttv/live_user_someone-320x180.jpg"))
    }

    @Test
    fun aRealPictureIsLeftAlone() {
        server.enqueue(
            MockResponse
                .Builder()
                .code(200)
                .body("picture")
                .build(),
        )

        assertEquals(200, codeFor("/previews-ttv/live_user_someone-320x180.jpg"))
    }

    @Test
    fun otherServersAreLeftAlone() {
        redirectTo("/404_preview.jpg")

        assertEquals(200, codeFor("/a.jpg", hosts = setOf("example.invalid")))
    }
}
