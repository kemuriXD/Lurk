package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.network.Backoff
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The reconnect attempt and the outage of one session. A connection counts as healthy once it delivers a chat message
 * or stays up for [healthyAfter]; only then do the backoff and the outage reset. A server that accepts each connection
 * and closes it again at once therefore still backs off, and the whole outage gets one reconnecting line.
 */
internal class Reconnects(
    private val backoff: Backoff,
    private val healthyAfter: Duration,
) {
    private var attempt = 0

    /** True once this outage has its reconnecting line; the next healthy connection ends the outage. */
    private var outageAnnounced = false

    /** When the current connection sent its first frame, or null while there is none. */
    private var connectedAt: Instant? = null
    private var healthy = false

    fun connected(at: Instant) {
        connectedAt = at
        healthy = false
    }

    fun messageArrived() {
        if (!healthy) markHealthy()
    }

    /** The current connection is gone; one that stayed up for [healthyAfter] counts as healthy. */
    fun ended(now: Instant) {
        val upSince = connectedAt
        if (!healthy && upSince != null && now - upSince >= healthyAfter) markHealthy()
        connectedAt = null
        healthy = false
    }

    /** Returns true when this drop starts a new outage, which then needs its reconnecting line. */
    fun startOutage(): Boolean {
        if (outageAnnounced) return false
        outageAnnounced = true
        return true
    }

    fun nextDelay(): Duration = backoff.delayFor(attempt++)

    private fun markHealthy() {
        healthy = true
        attempt = 0
        outageAnnounced = false
    }
}
