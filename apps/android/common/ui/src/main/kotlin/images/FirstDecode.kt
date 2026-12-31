package io.github.kemurixd.lurk.android.common.ui.images

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Has one [decode] go before all others, alone and once, while every picture asked for waits for it.
 *
 * The system's WebP decoder fills in its tables of functions the first time it needs them. Up to Android 10
 * nothing keeps a second thread from using a table that is only half there: it calls address 0, and the app is gone. A
 * list that decodes its first pictures side by side is where that happens.
 */
internal class FirstDecode(
    private val decode: () -> Unit,
) : Interceptor {
    private val turn = Mutex()

    @Volatile private var isOver = false

    suspend fun await() {
        if (isOver) return
        turn.withLock {
            if (isOver) return
            // Whoever began it may lose interest, but the others still have to wait for its end. That is noted in here,
            // because one who has lost interest doesn't get past this block.
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching(decode).onFailure { Log.w("FirstDecode", "The first picture could not be decoded", it) }
                isOver = true
            }
        }
    }

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        await()
        return chain.proceed()
    }
}

/** For the whole process, as the tables are. */
internal val firstDecode = FirstDecode { tinyPictures.forEach { file -> SAMPLES.forEach { decodeTiny(file, it) } } }

/** Gets the system ready to decode pictures. Called as the app starts, so that the first ones needn't wait for it. */
suspend fun prepareToDecode() = firstDecode.await()

/** Scaling and not scaling go through different tables. */
private val SAMPLES = listOf(1, 2)

/** WebP files of 16 by 16: with loss, the same with transparency, and without loss. Each has tables of its own. */
internal val tinyPictures =
    listOf(
        "UklGRkgAAABXRUJQVlA4IDwAAAAwAgCdASoQABAAAsBMJbACdLoAAwkvDDCqAAD++VJ8aDrnDjsoQ0Wmfraz3gK1oZ8gHs3sHgZ4B5yAAAA=",
        "UklGRpYAAABXRUJQVlA4WAoAAAAQAAAADwAADwAAQUxQSDQAAAARX0CkbZuih2NvRMSIyIGQttWkkEIKKaSQQgopTGEKUxjfO18hov9pcBlI" +
            "lGwMVh5cPPkBVlA4IDwAAAAwAgCdASoQABAAAsBMJbACdLoAAwkvDDCqAAD++VJ8aDrnDjsoQ0Wmfraz3gK1oZ8gHs3sHgZ4B5yAAAA=",
        "UklGRjoAAABXRUJQVlA4TC4AAAAvD8ADELkyRPQ/FuNf/+h/FIQEhAn+H9bkgZgAIm3b1OjQ/gkAmaohVZ90+7QE",
    )

internal fun decodeTiny(
    file: String,
    sample: Int,
): Bitmap? {
    val bytes = Base64.decode(file, Base64.DEFAULT)
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}
