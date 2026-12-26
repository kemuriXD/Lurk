package io.github.kemurixd.lurk.android.common.app.player

import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

/**
 * The session's view of the player: the same player, without the commands a live stream has no use for (a previous
 * or next item, a skip back or forward). The media notification builds its buttons from the session player's own
 * commands, whatever its controller was granted, so they have to go here. Seeking within the stream and to its
 * default position stay: the app's own engine uses them to go back to live.
 *
 * An error keeps its code and nothing else. Every controller is sent it, other apps' too, and the cause's text can name
 * the server a stream comes from.
 */
@UnstableApi
internal class LivePlayer(
    player: Player,
) : ForwardingSimpleBasePlayer(player) {
    private var error: PlaybackException? = null
    private var shownError: PlaybackException? = null

    override fun getState(): State {
        val state = super.getState()
        return state
            .buildUpon()
            .setAvailableCommands(state.availableCommands.withoutSkips())
            .setPlayerError(shown(state.playerError))
            .build()
    }

    /** The same object for the same error: listeners take another one for a new error. */
    private fun shown(error: PlaybackException?): PlaybackException? {
        if (error !== this.error) {
            this.error = error
            shownError = error?.let { PlaybackException(it.errorCodeName, null, it.errorCode) }
        }
        return shownError
    }
}

private val SKIPS =
    intArrayOf(
        Player.COMMAND_SEEK_TO_PREVIOUS,
        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_NEXT,
        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        Player.COMMAND_SEEK_BACK,
        Player.COMMAND_SEEK_FORWARD,
    )

private fun Player.Commands.withoutSkips(): Player.Commands = buildUpon().removeAll(*SKIPS).build()
