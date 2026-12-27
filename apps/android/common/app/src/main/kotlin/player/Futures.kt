package io.github.kemurixd.lurk.android.common.app.player

import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Suspends until the future completes. Cancelling the caller leaves the future running: a controller connection is
 * shared by every prepare, and a session command is already on its way.
 */
internal suspend fun <T> ListenableFuture<T>.await(): T =
    suspendCancellableCoroutine { continuation ->
        addListener(
            {
                try {
                    continuation.resume(get())
                } catch (e: ExecutionException) {
                    continuation.resumeWithException(e.cause ?: e)
                } catch (e: java.util.concurrent.CancellationException) {
                    continuation.cancel(e)
                }
            },
            MoreExecutors.directExecutor(),
        )
    }
