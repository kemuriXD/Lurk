package io.github.kemurixd.lurk.android.common.app.player

import android.net.Uri
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

/**
 * Keeps Media3 from building the notification anew while it would look the same. A live stream's playlist counts as a
 * change every second or two, and each notification holds up the main thread until the system has taken it.
 */
@UnstableApi
internal class QuietNotification(
    private val provider: MediaNotification.Provider,
) : MediaNotification.Provider by provider {
    private var shown: Look? = null
    private var isBuilt = false

    override fun createNotification(
        session: MediaSession,
        buttons: ImmutableList<CommandButton>,
        actions: MediaNotification.ActionFactory,
        onChanged: MediaNotification.Provider.Callback,
    ): MediaNotification {
        isBuilt = true
        return provider.createNotification(session, buttons, actions, onChanged)
    }

    /** Calls [pass], Media3's own update, unless what [player] has to show is there already. */
    fun update(
        player: Player,
        inForeground: Boolean,
        pass: () -> ListenableFuture<Void?>,
    ): ListenableFuture<Void?> {
        val look = lookOf(player, inForeground)
        if (look == shown) return Futures.immediateVoidFuture()
        forget()
        isBuilt = false
        val update = pass()
        // Media3 asks its own controller whether there is anything to show, and that can be a step behind the player.
        if (isBuilt) shown = look
        Futures.addCallback(update, forgetIfItFails, MoreExecutors.directExecutor())
        return update
    }

    /** The next update goes through, whatever it shows. */
    fun forget() {
        shown = null
    }

    private val forgetIfItFails =
        object : FutureCallback<Void?> {
            override fun onSuccess(result: Void?) = Unit

            override fun onFailure(t: Throwable) = forget()
        }

    private fun lookOf(
        player: Player,
        inForeground: Boolean,
    ): Look {
        val shows = player.mediaMetadata
        return Look(
            title = shows.title?.toString(),
            text = shows.artist?.toString(),
            picture = shows.artworkUri,
            offersPlay = Util.shouldShowPlayButton(player),
            canPause = player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE),
            hasTime = player.isPlaying && !player.isCurrentMediaItemDynamic,
            isIdle = player.playbackState == Player.STATE_IDLE,
            isEmpty = player.currentTimeline.isEmpty,
            inForeground = inForeground,
        )
    }

    private data class Look(
        val title: String?,
        val text: String?,
        val picture: Uri?,
        val offersPlay: Boolean,
        val canPause: Boolean,
        /** Media3 counts the time since the start for what isn't live. */
        val hasTime: Boolean,
        val isIdle: Boolean,
        val isEmpty: Boolean,
        val inForeground: Boolean,
    )
}
