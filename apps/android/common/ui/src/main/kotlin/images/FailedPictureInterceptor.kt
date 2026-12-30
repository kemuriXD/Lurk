package io.github.kemurixd.lurk.android.common.ui.images

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

private const val NOT_MODIFIED = 304

/**
 * Turns an answer without a picture into a failed call. The loader would keep the answer on the disk like a picture and
 * never ask again, though a stream that has just begun gets its preview a little later at the same address.
 */
internal object FailedPictureInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.isSuccessful || response.code == NOT_MODIFIED) return response
        response.close()
        throw IOException("no picture, ${response.code}")
    }
}
