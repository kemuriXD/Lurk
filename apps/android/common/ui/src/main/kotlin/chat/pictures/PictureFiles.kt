package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.Cache
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File

/** On disk, for all channels. What was used longest ago goes first. */
internal const val MOST_ON_DISK = 250L * 1024 * 1024

/** The largest emotes of 7TV have a few megabytes. */
private const val MOST_BYTES = 12L * 1024 * 1024
private const val A_YEAR = "public, max-age=31536000, immutable"

/** Loads the files of emotes and badges, and keeps them in [folder]. */
internal class PictureFiles(
    folder: File,
    mostOnDisk: Long,
    private val mostBytes: Long = MOST_BYTES,
) {
    private val client by lazy {
        OkHttpClient
            .Builder()
            .cache(Cache(folder, mostOnDisk))
            .addNetworkInterceptor(KeptForLong)
            .build()
    }

    /** Null when there is none, or none of a size that makes sense. Gives up when the caller is cancelled. */
    suspend fun load(url: String): ByteArray? {
        val address = url.toHttpUrlOrNull() ?: return null
        return runInterruptible(Dispatchers.IO) {
            client.newCall(Request(address)).execute().use { response ->
                val source = response.body.source()
                // Asks for one more than is allowed, to see whether there is.
                if (!response.isSuccessful || source.request(mostBytes + 1)) null else source.readByteArray()
            }
        }
    }
}

/** A changed emote gets a new address, so what is at one never changes, whatever the service says about keeping it. */
private object KeptForLong : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!response.isSuccessful) return response
        return response
            .newBuilder()
            .header("Cache-Control", A_YEAR)
            .removeHeader("Pragma")
            .removeHeader("Expires")
            .removeHeader("Vary")
            .build()
    }
}
