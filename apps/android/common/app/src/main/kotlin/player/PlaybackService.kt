package io.github.kemurixd.lurk.android.common.app.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.view.KeyEvent
import androidx.core.app.NotificationManagerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.kemurixd.lurk.android.common.app.R
import io.github.kemurixd.lurk.android.common.app.player.PlayerCommands.toLiveTuning
import io.github.kemurixd.lurk.android.common.app.player.PlayerCommands.toLoadControlSpec
import io.github.kemurixd.lurk.playback.BufferProfile
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Owns the app's one ExoPlayer and its `MediaSession`, so the notification, lock screen, headset and the in-app
 * [Media3PlayerEngine] all drive the same player.
 *
 * - Playlists load through the current session and segments straight from the CDN ([PlayerDataSourceFactory]).
 * - [PlayerCommands.CONFIGURE] swaps in a player whose `DefaultLoadControl` matches the stream's buffer profile: a
 *   load control is fixed once its player is built. [PlayerCommands.LIVE_TUNING] re-tunes the [LiveTuner].
 * - Removing the task, the notification's Stop button, dismissing the notification, a stop key and a stop from another
 *   app's controller (System UI, Bluetooth) ask `NowPlaying` to stop, through [CurrentSession], so the watching screen
 *   goes too.
 * - The notification (and so the platform session System UI and Bluetooth read) offers play or pause and Stop only:
 *   a live stream has no previous or next item and nothing to skip through. The session plays through a [LivePlayer],
 *   since the notification reads its buttons from the session player's commands.
 * - Media3 asks for a new notification with every playlist. Only one that looks different is made
 *   ([QuietNotification]).
 * - Unplugged headphones and another app that takes the sound pause it, and only the viewer starts it again.
 * - Paused, the service leaves the foreground after a minute but keeps its notification, and a refused foreground
 *   start pauses again. The notification goes with the service, and one left by a killed process is cleared at the
 *   next start ([clearLeftoverMediaNotification]).
 */
@UnstableApi
class PlaybackService :
    MediaSessionService(),
    KoinComponent {
    private val current: CurrentSession by inject()
    private val publisher: PlayerStatsPublisher by inject()

    private val http = DefaultHttpDataSource.Factory()
    private val watcher by lazy { PlaybackWatcher(publisher, { tuner.target }, { tuner.keepBehind(it) }) }
    private val notification by lazy {
        QuietNotification(DefaultMediaNotificationProvider.Builder(applicationContext).build())
    }
    private var session: MediaSession? = null
    private var tuner = LiveTuner()
    private var loadControl = loadControlOf(BufferProfile.BALANCED)

    internal val sessionCallback: MediaSession.Callback = Callback()

    /**
     * Android 12+ can refuse a foreground start from the background, say for a resume from Bluetooth or the lock
     * screen after the paused service left the foreground. Playback then pauses again rather than run unprotected,
     * where the system may freeze or kill it mid-stream. The stream stays loaded, so the notification still offers
     * Play, and `NowPlaying` follows the pause like any other.
     */
    private val foregroundRefused =
        object : Listener {
            override fun onForegroundServiceStartNotAllowedException() {
                session?.player?.pause()
                notification.forget()
                triggerNotificationUpdate()
            }
        }

    override fun onCreate() {
        super.onCreate()
        silenceMedia3()
        setMediaNotificationProvider(notification)
        // A paused stream lets the service leave the foreground after a minute (Media3's default holds it 10), so
        // the system can reclaim the app. The notification stays, so Play still resumes; a quick resume needs no new
        // foreground start.
        setForegroundServiceTimeoutMs(PAUSED_FOREGROUND_TIMEOUT_MS)
        setListener(foregroundRefused)
        val player = buildPlayer()
        session =
            MediaSession
                .Builder(this, LivePlayer(player))
                .setCallback(sessionCallback)
                .apply { openApp()?.let(::setSessionActivity) }
                .build()
        watcher.watch(player)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // The system wants a notification in answer to a media key that starts the service.
        if (intent?.action == Intent.ACTION_MEDIA_BUTTON) notification.forget()
        return super.onStartCommand(intent, flags, startId)
    }

    // Not onUpdateNotification: once Media3 has seen its own version of that run, it builds one after every call.
    override fun onUpdateNotificationAsync(
        session: MediaSession,
        startInForegroundRequired: Boolean,
    ): ListenableFuture<Void?> =
        notification.update(session.player, startInForegroundRequired) {
            super.onUpdateNotificationAsync(session, startInForegroundRequired)
        }

    override fun onTaskRemoved(rootIntent: Intent?) {
        current.requestStop()
        pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        clearListener()
        watcher.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
        // Media3 leaves the last notification in place when the service ends; nothing can resume from it now.
        NotificationManagerCompat.from(this).cancel(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)
    }

    /** The start of every load. Swaps in a player with [spec]'s load control, unless the current one has it already. */
    private fun configure(spec: LoadControlSpec) {
        watcher.expectNewItem()
        val session = session ?: return
        if (spec == loadControl) return
        loadControl = spec
        val old = session.player
        val player = buildPlayer()
        session.player = LivePlayer(player)
        watcher.watch(player)
        old.release()
    }

    private fun buildPlayer(): ExoPlayer {
        tuner = LiveTuner()
        val spec = loadControl
        val loads =
            DefaultLoadControl
                .Builder()
                .setBufferDurationsMsForStreaming(
                    spec.minBufferMs,
                    spec.maxBufferMs,
                    spec.playbackBufferMs,
                    spec.rebufferBufferMs,
                ).build()
        return ExoPlayer
            .Builder(this, LurkRenderersFactory(this))
            .setLoadControl(loads)
            .setLivePlaybackSpeedControl(tuner)
            .setMediaSourceFactory(HlsMediaSource.Factory(PlayerDataSourceFactory(current, http)))
            .setAudioAttributes(MEDIA_AUDIO, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }

    /**
     * The notification's Stop, its dismissal or a stop key: `NowPlaying` closes the stream, and the player is emptied
     * here as well so the notification goes at once (Media3 keeps it for a stopped player, not for an empty one). The
     * service then leaves the foreground and stops; the in-app controller's binding keeps it alive until the next
     * stream.
     */
    private fun stopAndClear() {
        current.requestStop()
        session?.player?.run {
            stop()
            clearMediaItems()
        }
        pauseAllPlayersAndStopSelf()
    }

    private fun stopButton(): CommandButton =
        CommandButton
            .Builder(CommandButton.ICON_STOP)
            .setDisplayName(getString(R.string.notification_stop))
            .setSessionCommand(PlayerCommands.STOP)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()

    /** Opens the app. Its one activity answers the plain launch intent on every device, a TV included. */
    private fun openApp(): PendingIntent? {
        val open = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        return PendingIntent.getActivity(
            this,
            0,
            open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private inner class Callback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val builder = MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
            return when {
                // Media3 knows its notification controller by package name and a connection hint, which the
                // connecting app supplies: only this app's own uid makes it the notification.
                isOwn(controller) && session.isMediaNotificationController(controller) -> {
                    builder
                        .setAvailablePlayerCommands(NOTIFICATION_PLAYER_COMMANDS)
                        .setAvailableSessionCommands(SessionCommands.Builder().add(PlayerCommands.STOP).build())
                        .setMediaButtonPreferences(listOf(stopButton()))
                }

                // Other apps (System UI, Bluetooth, the lock screen) get transport only: no loading their own media
                // through the current session, which would hand them its route and the grant's headers.
                !isOwn(controller) -> {
                    builder.setAvailablePlayerCommands(FOREIGN_PLAYER_COMMANDS)
                }

                // This app's own controller (the engine) also gets the custom commands.
                else -> {
                    builder.setAvailableSessionCommands(
                        MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                            .buildUpon()
                            .apply { PlayerCommands.ALL.forEach { add(it) } }
                            .build(),
                    )
                }
            }.build()
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            if (isOwn(controller)) {
                super.onAddMediaItems(mediaSession, controller, mediaItems)
            } else {
                Futures.immediateFailedFuture(UnsupportedOperationException())
            }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            if (isOwn(controller)) {
                super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            } else {
                Futures.immediateFailedFuture(UnsupportedOperationException())
            }

        private fun isOwn(controller: MediaSession.ControllerInfo) = controller.uid == Process.myUid()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                PlayerCommands.STOP.customAction -> stopAndClear()
                PlayerCommands.CONFIGURE.customAction -> configure(args.toLoadControlSpec())
                PlayerCommands.LIVE_TUNING.customAction -> tuner.tune(args.toLiveTuning())
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            val dismissed = intent.getBooleanExtra(MediaNotification.NOTIFICATION_DISMISSED_EVENT_KEY, false)
            if (dismissed || intent.isStopKey()) stopAndClear()
            // Media3 still handles the event itself.
            return false
        }

        @Deprecated("Deprecated in Java") // Its replacement changes what a controller may do; this only listens.
        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int,
        ): Int {
            // A stop from System UI, the lock screen or a Bluetooth device closes the stream as the in-app close does.
            // The app's own stops come from the engine, which `NowPlaying` is already stopping.
            if (playerCommand == Player.COMMAND_STOP && !isOwn(controller)) current.requestStop()
            return SessionResult.RESULT_SUCCESS
        }
    }

    private companion object {
        /** How long a paused service stays in the foreground. */
        const val PAUSED_FOREGROUND_TIMEOUT_MS = 60_000L

        @Suppress("DEPRECATION") // getParcelableExtra(name, class) is API 33 and up.
        fun Intent.isStopKey(): Boolean {
            val key = getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
            return key.action == KeyEvent.ACTION_DOWN && key.keyCode == KeyEvent.KEYCODE_MEDIA_STOP
        }

        /**
         * The notification's player commands: play and pause, stop and the reads, with no seeking. Its custom Stop
         * button is the only other control.
         */
        val NOTIFICATION_PLAYER_COMMANDS: Player.Commands =
            Player.Commands
                .Builder()
                .addAll(
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_STOP,
                    Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_GET_TIMELINE,
                    Player.COMMAND_GET_METADATA,
                    Player.COMMAND_GET_AUDIO_ATTRIBUTES,
                    Player.COMMAND_GET_VOLUME,
                    Player.COMMAND_GET_DEVICE_VOLUME,
                    Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS,
                    Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS,
                    Player.COMMAND_RELEASE,
                ).build()

        /** Transport and reads only: play and pause, stop, back to live, and what is playing. */
        val FOREIGN_PLAYER_COMMANDS: Player.Commands =
            Player.Commands
                .Builder()
                .addAll(
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_STOP,
                    Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                    Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_GET_TIMELINE,
                    Player.COMMAND_GET_METADATA,
                ).build()

        val MEDIA_AUDIO: AudioAttributes =
            AudioAttributes
                .Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
    }
}

/**
 * Cancels a media notification left behind by a process that was killed while it showed one (paused, out of the
 * foreground). Called as the app starts, before any session posts its own: the record would otherwise stay, hidden,
 * with nothing behind it.
 */
fun clearLeftoverMediaNotification(context: Context) {
    NotificationManagerCompat.from(context).cancel(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)
}
