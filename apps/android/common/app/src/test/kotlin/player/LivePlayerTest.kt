package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LivePlayerTest {
    @Test
    fun aLiveStreamOffersNoSkipOrSeekThroughCommands() {
        val live = LivePlayer(EverythingPlayer())

        val commands = live.availableCommands

        for (hidden in SKIPS) {
            assertFalse(commands.contains(hidden), "the session offers $hidden on a live stream")
            assertFalse(live.isCommandAvailable(hidden), "the session offers $hidden on a live stream")
        }
        // What the app's own engine needs to go back to live, and the transport everyone gets.
        assertTrue(commands.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
        assertTrue(commands.contains(Player.COMMAND_SEEK_TO_DEFAULT_POSITION))
        assertTrue(commands.contains(Player.COMMAND_PLAY_PAUSE))
        assertTrue(commands.contains(Player.COMMAND_STOP))
    }

    @Test
    fun anErrorKeepsOnlyItsCode() {
        val inner = EverythingPlayer()
        val live = LivePlayer(inner)
        val told = mutableListOf<PlaybackException>()
        live.addListener(
            object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    told += error
                }
            },
        )
        live.playerError

        inner.fail()
        repeat(2) {
            inner.dropStop()
            shadowOf(Looper.getMainLooper()).idle()
        }

        val error = told.single()
        assertEquals(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, error.errorCode)
        assertNull(error.cause)
        assertNull(playlistMarkerIn(error.toString()), "$error")
    }

    @Test
    fun listenersAreToldTheFilteredCommands() {
        val inner = EverythingPlayer()
        val live = LivePlayer(inner)
        var told: Player.Commands? = null
        live.addListener(
            object : Player.Listener {
                override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
                    told = availableCommands
                }
            },
        )
        live.availableCommands

        inner.dropStop()
        shadowOf(Looper.getMainLooper()).idle()

        val commands = told ?: error("no command change was reported")
        assertFalse(commands.contains(Player.COMMAND_STOP))
        for (hidden in SKIPS) assertFalse(commands.contains(hidden), "listeners were told about $hidden")
    }

    /** A player that offers every command, as ExoPlayer does on a seekable live window. */
    private class EverythingPlayer : SimpleBasePlayer(Looper.getMainLooper()) {
        private var commands =
            Player.Commands
                .Builder()
                .addAllCommands()
                .build()

        fun dropStop() {
            commands = commands.buildUpon().remove(Player.COMMAND_STOP).build()
            invalidateState()
        }

        private var error: PlaybackException? = null

        fun fail() {
            val code = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
            error = PlaybackException("https://edge.example.net/a.m3u8?token=t", IOException("edge.example.net"), code)
            invalidateState()
        }

        override fun getState(): State =
            State
                .Builder()
                .setAvailableCommands(commands)
                .setPlayerError(error)
                .setPlaylist(listOf(MediaItemData.Builder("live").setMediaItem(MediaItem.EMPTY).build()))
                .build()

        override fun handleRelease(): ListenableFuture<*> = Futures.immediateVoidFuture()
    }

    private companion object {
        val SKIPS =
            listOf(
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
            )
    }
}
