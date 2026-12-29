package io.github.kemurixd.lurk.android.common.app.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.io.InterruptedIOException

/**
 * Loads one playlist through the current session's [io.github.kemurixd.lurk.playback.PlaylistFetcher], so it takes
 * the session's route (proxy or direct) and feeds its ad tracker.
 *
 * [open] blocks the player's loader thread on the fetch, which runs on [Dispatchers.IO]. [close] from another thread
 * and an interrupt of the loader thread (how Media3's `Loader` cancels a load) both cancel the fetch.
 *
 * Exceptions never carry the URL in their message: its query holds the playback token, and a template route's path can
 * hold a key. A failed request's [HttpDataSource.InvalidResponseCodeException] keeps only the scheme and host.
 */
@UnstableApi
internal class SessionPlaylistDataSource(
    private val current: CurrentSession,
) : BaseDataSource(true) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var pending: Deferred<Outcome<String>>? = null

    @Volatile
    private var closed = false

    // close() may run on another thread while open() waits, so what it touches is volatile.
    @Volatile
    private var started = false

    @Volatile
    private var uri: Uri? = null

    @Volatile
    private var bytes = ByteArray(0)

    @Volatile
    private var remaining = 0

    private var position = 0

    override fun open(dataSpec: DataSpec): Long {
        closed = false
        val fetcher = current.fetcher ?: throw IOException("No playback session")
        transferInitializing(dataSpec)
        uri = dataSpec.uri
        val fetch = scope.async { fetcher.fetch(dataSpec.uri.toString()) }
        pending = fetch
        if (closed) fetch.cancel()
        val text =
            when (val outcome = await(fetch)) {
                is Outcome.Success -> outcome.value
                is Outcome.Failure -> throw failure(outcome.error, dataSpec)
            }
        bytes = text.encodeToByteArray()
        position = dataSpec.position.toInt().coerceIn(0, bytes.size)
        val available = bytes.size - position
        remaining =
            if (dataSpec.length == C.LENGTH_UNSET.toLong()) available else minOf(available, dataSpec.length.toInt())
        transferStarted(dataSpec)
        started = true
        return remaining.toLong()
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (remaining == 0) return if (length == 0) 0 else C.RESULT_END_OF_INPUT
        val count = minOf(length, remaining)
        bytes.copyInto(buffer, offset, position, position + count)
        position += count
        remaining -= count
        if (count > 0) bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        closed = true
        pending?.cancel()
        pending = null
        uri = null
        // A close from another thread while open() waits only cancels; the loader thread then fails the open.
        if (started) {
            started = false
            bytes = ByteArray(0)
            remaining = 0
            transferEnded()
        }
    }

    private fun await(fetch: Deferred<Outcome<String>>): Outcome<String> =
        try {
            runBlocking { fetch.await() }
        } catch (e: InterruptedException) {
            fetch.cancel()
            // Keep the interrupt for whoever owns the thread; Media3's Loader clears it after a cancelled load.
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Playlist load interrupted").apply { initCause(e) }
        } catch (e: CancellationException) {
            throw InterruptedIOException("Playlist load cancelled").apply { initCause(e) }
        }

    private fun failure(
        error: LurkError,
        dataSpec: DataSpec,
    ): IOException =
        if (error is LurkError.Http) {
            HttpDataSource.InvalidResponseCodeException(
                error.code,
                null,
                null,
                emptyMap(),
                dataSpec.withUri(originOf(dataSpec.uri)),
                ByteArray(0),
            )
        } else {
            IOException("Playlist fetch failed: $error")
        }

    private companion object {
        fun originOf(uri: Uri): Uri =
            Uri
                .Builder()
                .scheme(uri.scheme)
                .encodedAuthority(uri.host)
                .build()
    }
}
