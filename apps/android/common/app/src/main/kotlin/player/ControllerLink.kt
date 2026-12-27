package io.github.kemurixd.lurk.android.common.app.player

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.ExecutionException

/** [Media3PlayerEngine]'s connection to [PlaybackService]. Main thread only. */
internal interface ControllerLink {
    /** Called when a connected player goes away; the next [connect] connects again. */
    var onDisconnected: () -> Unit

    /** The connected player, connecting first if needed. Throws when the connection fails. */
    suspend fun connect(): Player

    /** Sends a custom command and waits until the service has run it. */
    suspend fun send(
        command: SessionCommand,
        args: Bundle,
    )

    /** Sends a custom command without waiting; dropped while not connected. */
    fun post(
        command: SessionCommand,
        args: Bundle,
    )
}

/**
 * A [ControllerLink] over a `MediaController` built from a `SessionToken` for [PlaybackService]. It stays connected
 * once connected. A cancelled [connect] leaves the connection going for the next caller, so the service never has more
 * than one controller of this app.
 */
internal class MediaControllerLink(
    private val context: Context,
) : ControllerLink {
    override var onDisconnected: () -> Unit = {}

    private var controller: MediaController? = null
    private var connecting: ListenableFuture<MediaController>? = null

    private val listener =
        object : MediaController.Listener {
            override fun onDisconnected(controller: MediaController) {
                if (controller !== this@MediaControllerLink.controller) return
                this@MediaControllerLink.controller = null
                onDisconnected()
            }
        }

    override suspend fun connect(): Player = controller?.takeIf { it.isConnected } ?: (connecting ?: build()).await()

    override suspend fun send(
        command: SessionCommand,
        args: Bundle,
    ) {
        controller?.sendCustomCommand(command, args)?.await()
    }

    override fun post(
        command: SessionCommand,
        args: Bundle,
    ) {
        controller?.sendCustomCommand(command, args)
    }

    /**
     * The new controller is kept as soon as it is there, whoever waits for it. A caller cancelled at that very moment
     * would otherwise leave it connected and unknown, and the next one would add another.
     */
    private fun build(): ListenableFuture<MediaController> {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).setListener(listener).buildAsync()
        connecting = future
        future.addListener(
            {
                connecting = null
                controller =
                    try {
                        future.get()
                    } catch (_: ExecutionException) {
                        // Whoever waits for it gets the failure; the next connect tries again.
                        null
                    }
            },
            MoreExecutors.directExecutor(),
        )
        return future
    }
}
