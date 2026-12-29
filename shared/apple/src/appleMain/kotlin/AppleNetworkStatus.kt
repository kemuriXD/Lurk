package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.network.NetworkStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Network.nw_path_get_status
import platform.Network.nw_path_is_expensive
import platform.Network.nw_path_monitor_cancel
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_unsatisfied
import platform.darwin.dispatch_get_main_queue

/** Watches the device's network and says how it is on the main thread: once soon after the start, then on changes. */
internal interface PathMonitor {
    fun start(onPath: (online: Boolean, expensive: Boolean) -> Unit)

    fun cancel()
}

/** The system's own monitor. A network that only comes up when something connects counts as there. */
internal class SystemPathMonitor : PathMonitor {
    private val monitor = nw_path_monitor_create()

    override fun start(onPath: (online: Boolean, expensive: Boolean) -> Unit) {
        nw_path_monitor_set_queue(monitor, dispatch_get_main_queue())
        nw_path_monitor_set_update_handler(monitor) { path ->
            onPath(nw_path_get_status(path) != nw_path_status_unsatisfied, nw_path_is_expensive(path))
        }
        nw_path_monitor_start(monitor)
    }

    override fun cancel() = nw_path_monitor_cancel(monitor)
}

/**
 * The device's network. It counts as online until the system has answered, so that a start never shows "You're
 * offline" for a moment. Make and [close] it on the main thread.
 */
internal class AppleNetworkStatus(
    private val monitor: PathMonitor,
) : NetworkStatus {
    private val online = MutableStateFlow(true)
    private val metered = MutableStateFlow(false)
    override val isOnline: StateFlow<Boolean> = online.asStateFlow()
    override val isMetered: StateFlow<Boolean> = metered.asStateFlow()

    private var closed = false

    init {
        monitor.start { isOnline, isExpensive ->
            // An answer can already be on its way when the monitor is cancelled.
            if (!closed) {
                // First, because a stream that starts again once there is a network picks its quality by this.
                metered.value = isExpensive
                online.value = isOnline
            }
        }
    }

    fun close() {
        if (closed) return
        closed = true
        monitor.cancel()
    }
}
