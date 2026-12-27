package io.github.kemurixd.lurk.android.common.ui.video

/**
 * At most one waiting sync of type [T]. A new one lets the last go first, and each is marked ready once: a sync that is
 * never let go holds up the window until the system gives up on it.
 */
internal class PendingSync<T : Any>(
    private val markReady: (T) -> Unit,
) {
    private var pending: T? = null

    fun replace(next: () -> T) {
        release()
        pending = next()
    }

    fun release() {
        val sync = pending ?: return
        pending = null
        markReady(sync)
    }
}
