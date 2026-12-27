package io.github.kemurixd.lurk.android.common.ui.images

import okhttp3.Interceptor
import okhttp3.Response

private const val NOT_FOUND = 404

/**
 * Twitch answers for a preview that doesn't exist with a redirect to a grey picture. Seen as a failure instead, the
 * row keeps its own empty box and nothing grey is cached.
 */
internal class MissingPreviewInterceptor(
    private val hosts: Set<String>,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val url = response.request.url
        if (url.host !in hosts || "404_preview" !in url.encodedPath) return response
        return response.newBuilder().code(NOT_FOUND).build()
    }
}
