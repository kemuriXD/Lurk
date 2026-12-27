package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.os.Bundle
import android.os.Looper
import android.os.Process
import android.view.KeyEvent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionResult
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.app.player.PlayerCommands.toBundle
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.feature.player.MediaInfo
import io.github.kemurixd.lurk.feature.player.PlaybackStats
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.LiveTuning
import io.github.kemurixd.lurk.playback.PlaylistFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import java.util.concurrent.ExecutionException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** A playlist that never arrives: the player keeps loading. */
private object NoAnswer : PlaylistFetcher {
    override suspend fun fetch(url: String): Outcome<String> = awaitCancellation()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlaybackServiceTest {
    private val current = CurrentSession()
    private val stopRequests = mutableListOf<Unit>()
    private val collector = CoroutineScope(Dispatchers.Unconfined)
    private lateinit var controller: ServiceController<PlaybackService>

    @Before
    fun setUp() {
        startKoin {
            modules(
                module {
                    single { current }
                    single { PlayerStatsPublisher() }
                },
            )
        }
        collector.launch { current.stopRequests.collect { stopRequests += it } }
        controller = Robolectric.buildService(PlaybackService::class.java).create()
    }

    private var destroyed = false

    @After
    fun tearDown() {
        if (!destroyed) controller.destroy()
        collector.cancel()
        stopKoin()
    }

    @Test
    fun taskRemovedStopsNowPlaying() {
        controller.get().onTaskRemoved(Intent())
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, stopRequests.size)
    }

    @Test
    fun notificationDismissStopsNowPlaying() {
        val service = controller.get()
        val session = assertNotNull(service.onGetSession(notificationController()))
        val dismissed =
            Intent(Intent.ACTION_MEDIA_BUTTON)
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_STOP))
                .putExtra(MediaNotification.NOTIFICATION_DISMISSED_EVENT_KEY, true)

        session.player.setMediaItem(liveMediaItem(MASTER_URL, TUNING, INFO))

        service.sessionCallback.onMediaButtonEvent(session, notificationController(), dismissed)

        assertEquals(1, stopRequests.size)
        // Cleared, not only stopped: Media3 keeps the notification for a stopped player and drops it for an empty one.
        assertEquals(0, session.player.mediaItemCount)
    }

    @Test
    fun notificationGetsPlayPauseAndStopOnly() {
        val service = controller.get()
        val notification = mediaNotificationController(service)
        val session = assertNotNull(service.onGetSession(notification))
        assertTrue(session.isMediaNotificationController(notification))

        val result = service.sessionCallback.onConnect(session, notification)

        assertTrue(result.isAccepted)
        val commands = result.availablePlayerCommands
        assertTrue(commands.contains(Player.COMMAND_PLAY_PAUSE))
        assertTrue(commands.contains(Player.COMMAND_GET_METADATA))
        for (live in LIVE_ONLY_HIDDEN) {
            assertFalse(
                commands.contains(live),
                "the notification offers $live on a live stream",
            )
        }
        val stop = assertNotNull(result.mediaButtonPreferences).single()
        assertEquals(PlayerCommands.STOP, stop.sessionCommand)
        assertEquals(CommandButton.ICON_STOP, stop.icon)
        assertEquals("Stop", stop.displayName.toString())
        assertTrue(PlayerCommands.STOP in result.availableSessionCommands.commands)
        assertFalse(PlayerCommands.CONFIGURE in result.availableSessionCommands.commands)
    }

    @Test
    fun sessionPlayerHidesSkipsFromTheNotification() {
        // The notification builds its buttons from the session player's own commands, not the notification
        // controller's: the player itself must not offer a previous or next item.
        val service = controller.get()
        val session = assertNotNull(service.onGetSession(mediaNotificationController(service)))

        assertTrue(session.player is LivePlayer, "the session plays through ${session.player::class.simpleName}")
    }

    @Test
    fun aNewBufferProfileKeepsTheSessionOnTheLivePlayer() {
        // CONFIGURE swaps in a new player for another load control; the notification must still see no skips.
        val service = controller.get()
        val session = assertNotNull(service.onGetSession(notificationController()))
        val before = session.player
        val other = BufferProfile.entries.first { it != BufferProfile.BALANCED }

        service.sessionCallback.onCustomCommand(
            session,
            notificationController(),
            PlayerCommands.CONFIGURE,
            other.toBundle(),
        )

        assertTrue(session.player !== before, "the player was not swapped")
        assertTrue(session.player is LivePlayer, "the session plays through ${session.player::class.simpleName}")
    }

    @Test
    fun aNewLoadForgetsTheStatsOfTheStreamBefore() {
        val service = controller.get()
        val session = assertNotNull(service.onGetSession(notificationController()))
        val publisher = GlobalContext.get().get<PlayerStatsPublisher>()
        publisher.publish(PlaybackStats(852, 480, 30f, null, 1_400_000, 10.seconds, 30.seconds, 0, 2.seconds))

        service.sessionCallback.onCustomCommand(
            session,
            notificationController(),
            PlayerCommands.CONFIGURE,
            BufferProfile.BALANCED.toBundle(),
        )

        assertNull(publisher.stats.value)
    }

    @Test
    fun stopButtonStopsNowPlayingAndClearsThePlayer() {
        val service = controller.get()
        val notification = mediaNotificationController(service)
        val session = assertNotNull(service.onGetSession(notification))
        session.player.setMediaItem(liveMediaItem(MASTER_URL, TUNING, INFO))

        val result = service.sessionCallback.onCustomCommand(session, notification, PlayerCommands.STOP, Bundle.EMPTY)

        assertEquals(SessionResult.RESULT_SUCCESS, result.get().resultCode)
        assertEquals(1, stopRequests.size)
        assertEquals(0, session.player.mediaItemCount)
    }

    @Test
    fun platformSessionShowsTheChannelAndTitle() {
        val service = controller.get()
        val session = assertNotNull(service.onGetSession(notificationController()))

        session.player.setMediaItem(liveMediaItem(MASTER_URL, TUNING, INFO))
        shadowOf(Looper.getMainLooper()).idle()

        val (metadata, _) = legacyView(session)
        assertEquals("Streamer One", metadata.getString(MediaMetadata.METADATA_KEY_TITLE))
        assertEquals("Speedrunning all night", metadata.getString(MediaMetadata.METADATA_KEY_ARTIST))
        for (key in metadata.keySet()) {
            @Suppress("DEPRECATION")
            assertFalse(metadata.get(key)?.toString() == "null", "$key is the text null")
        }
    }

    @Test
    fun anotherAppPosingAsTheNotificationGetsTransportOnly() {
        // Media3 recognises its notification controller by package name and a connection hint, both of which the
        // connecting app supplies. Only this app's own uid makes it the notification.
        val service = controller.get()
        val impostor = mediaNotificationController(service, uid = Process.myUid() + FOREIGN_OFFSET)
        val session = assertNotNull(service.onGetSession(impostor))
        assertTrue(session.isMediaNotificationController(impostor))

        val result = service.sessionCallback.onConnect(session, impostor)

        val foreign = controllerInfo(Process.myUid() + FOREIGN_OFFSET, "com.example.other")
        val asForeign = service.sessionCallback.onConnect(session, foreign)
        assertEquals(asForeign.availablePlayerCommands, result.availablePlayerCommands)
        assertFalse(PlayerCommands.STOP in result.availableSessionCommands.commands)
        assertNull(result.mediaButtonPreferences)
    }

    @Test
    fun foreignControllerGetsTransportOnly() {
        val service = controller.get()
        val foreign = controllerInfo(Process.myUid() + FOREIGN_OFFSET, "com.example.other")
        val session = assertNotNull(service.onGetSession(foreign))

        val result = service.sessionCallback.onConnect(session, foreign)

        assertTrue(result.isAccepted)
        val commands = result.availablePlayerCommands
        for (allowed in TRANSPORT) assertTrue(commands.contains(allowed), "missing $allowed")
        for (denied in MEDIA_COMMANDS) assertFalse(commands.contains(denied), "foreign app has $denied")
        assertFalse(PlayerCommands.CONFIGURE in result.availableSessionCommands.commands)
    }

    @Test
    fun ownControllerKeepsMediaAndCustomCommands() {
        val service = controller.get()
        val own = controllerInfo(Process.myUid(), "io.github.kemurixd.lurk")
        val session = assertNotNull(service.onGetSession(own))

        val result = service.sessionCallback.onConnect(session, own)

        assertTrue(result.availablePlayerCommands.contains(Player.COMMAND_SET_MEDIA_ITEM))
        assertTrue(result.availablePlayerCommands.contains(Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS))
        assertTrue(PlayerCommands.CONFIGURE in result.availableSessionCommands.commands)
    }

    @Test
    fun foreignAddAndSetMediaItemsAreRejected() {
        val service = controller.get()
        val foreign = controllerInfo(Process.myUid() + FOREIGN_OFFSET, "com.example.other")
        val session = assertNotNull(service.onGetSession(foreign))
        val items = listOf(MediaItem.fromUri("https://evil.example.net/playlist.m3u8"))

        val added = service.sessionCallback.onAddMediaItems(session, foreign, items)
        val set = service.sessionCallback.onSetMediaItems(session, foreign, items, 0, 0)

        assertFailsWith<ExecutionException> { added.get() }
        assertFailsWith<ExecutionException> { set.get() }
    }

    @Test
    fun ownAddMediaItemsAreAccepted() {
        val service = controller.get()
        val own = controllerInfo(Process.myUid(), "io.github.kemurixd.lurk")
        val session = assertNotNull(service.onGetSession(own))
        val items = listOf(MediaItem.fromUri("https://usher.example.net/master.m3u8"))

        assertEquals(items, service.sessionCallback.onAddMediaItems(session, own, items).get())
    }

    @Test
    fun taskRemovedOnAServiceThatWasNeverStartedStillStops() {
        // The controller here only creates the service, as binding does: Media3 has not started it, or has stopped it.
        // The system only calls onTaskRemoved on a started service; this pins what happens when it does.
        controller.get().onTaskRemoved(null)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, stopRequests.size)
    }

    @Test
    fun foreignStopStopsNowPlaying() {
        val service = controller.get()
        val foreign = controllerInfo(Process.myUid() + FOREIGN_OFFSET, "com.android.systemui")
        val session = assertNotNull(service.onGetSession(foreign))

        val result = service.sessionCallback.onPlayerCommandRequest(session, foreign, Player.COMMAND_STOP)

        assertEquals(SessionResult.RESULT_SUCCESS, result)
        assertEquals(1, stopRequests.size)
    }

    @Test
    fun ownStopIsTheEnginesAndNotAStopRequest() {
        val service = controller.get()
        val own = controllerInfo(Process.myUid(), "io.github.kemurixd.lurk")
        val session = assertNotNull(service.onGetSession(own))

        service.sessionCallback.onPlayerCommandRequest(session, own, Player.COMMAND_STOP)
        service.sessionCallback.onPlayerCommandRequest(session, own, Player.COMMAND_PLAY_PAUSE)

        assertEquals(0, stopRequests.size)
    }

    @Test
    fun foreignPlayPauseIsNotAStop() {
        val service = controller.get()
        val foreign = controllerInfo(Process.myUid() + FOREIGN_OFFSET, "com.android.systemui")
        val session = assertNotNull(service.onGetSession(foreign))

        service.sessionCallback.onPlayerCommandRequest(session, foreign, Player.COMMAND_PLAY_PAUSE)

        assertEquals(0, stopRequests.size)
    }

    @Test
    fun stopKeyStopsNowPlaying() {
        val service = controller.get()
        val headset = controllerInfo(Process.myUid() + FOREIGN_OFFSET, "com.android.bluetooth")
        val session = assertNotNull(service.onGetSession(headset))
        val stop =
            Intent(Intent.ACTION_MEDIA_BUTTON)
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_STOP))

        service.sessionCallback.onMediaButtonEvent(session, headset, stop)

        assertEquals(1, stopRequests.size)
    }

    @Test
    fun aPausedStreamLeavesTheForegroundAfterAMinute() {
        // Media3 keeps a paused service in the foreground for 10 minutes by default, and the system can't reclaim the
        // app meanwhile; a minute still covers a quick resume without a new foreground start.
        // Media3 1.11.1 internals (no public getter): if an upgrade renames them, re-check the names, not the logic.
        val notifications = MediaSessionService::class.java.getDeclaredMethod("getMediaNotificationManager")
        val manager = notifications.apply { isAccessible = true }.invoke(controller.get())
        val timeout = manager.javaClass.getDeclaredField("userEngagedTimeoutMs").apply { isAccessible = true }

        assertEquals(60_000L, timeout.getLong(manager))
    }

    @Test
    fun aRefusedForegroundStartLeavesPlaybackPausedWithItsStream() {
        // Android 12+ can refuse a foreground start from the background (a resume from Bluetooth or the lock screen).
        // Media3 then calls the service's listener; playback must stop cleanly, not run on unprotected.
        val service = controller.get()
        val player = playingPlayer()
        player.setMediaItem(liveMediaItem(MASTER_URL, TUNING, INFO))
        // Media3 1.11.1 internal (no public getter for the listener): re-check the name after an upgrade.
        val listener =
            MediaSessionService::class.java
                .getDeclaredMethod("getListener")
                .apply { isAccessible = true }
                .invoke(service) as MediaSessionService.Listener

        listener.onForegroundServiceStartNotAllowedException()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(player.playWhenReady)
        // The stream stays loaded, so the notification can still offer Play.
        assertEquals(1, player.mediaItemCount)
        assertTrue(stopRequests.isEmpty())
    }

    @Test
    fun theServiceEndingTakesItsNotificationWithIt() {
        val manager = postMediaNotification()

        controller.destroy()
        destroyed = true

        assertNull(shadowOf(manager).getNotification(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID))
    }

    @Test
    fun aMediaNotificationLeftByAKilledProcessIsClearedAtStart() {
        val manager = postMediaNotification()

        clearLeftoverMediaNotification(ApplicationProvider.getApplicationContext())

        assertNull(shadowOf(manager).getNotification(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID))
    }

    /** Posts a notification under Media3's id, as a paused session's notification outlives a killed process. */
    private fun postMediaNotification(): NotificationManager {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("test", "test", NotificationManager.IMPORTANCE_LOW))
        val notification =
            Notification
                .Builder(context, "test")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build()
        manager.notify(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, notification)
        assertNotNull(shadowOf(manager).getNotification(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID))
        return manager
    }

    @Test
    fun aCallPausesTheStreamAndItsEndStartsNothing() {
        // The player asks for the sound once it has something to load.
        current.fetcher = NoAnswer
        val player = playingPlayer()
        player.setMediaItem(liveMediaItem(MASTER_URL, TUNING, INFO))
        player.prepare()
        val audio =
            shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(AudioManager::class.java))
        waitUntil { audio.lastAudioFocusRequest != null }
        val listener = audio.lastAudioFocusRequest.listener

        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        waitUntil { !player.playWhenReady }
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        settle()

        assertFalse(player.playWhenReady)
    }

    @Test
    fun unpluggedHeadphonesPauseTheStream() {
        val player = playingPlayer()
        val context = ApplicationProvider.getApplicationContext<Context>()
        settle()

        context.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        waitUntil { !player.playWhenReady }

        assertFalse(player.playWhenReady)
    }

    /** The player hands audio work to a thread of its own, so the main looper has to run in between. */
    private fun waitUntil(condition: () -> Boolean) {
        val end = System.nanoTime() + WAIT_NANOS
        while (!condition()) {
            check(System.nanoTime() < end) { "Waited too long" }
            settle()
        }
    }

    private fun settle() {
        repeat(SETTLE_ROUNDS) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
    }

    @Test
    fun platformSessionShowsNoPlaylistUrl() {
        val service = controller.get()
        val session = assertNotNull(service.onGetSession(notificationController()))

        for (url in listOf(MASTER_URL, AUDIO_URL, WEAVER_URL, KICK_URL)) {
            session.player.setMediaItem(liveMediaItem(url, TUNING, INFO))
            shadowOf(Looper.getMainLooper()).idle()

            val (metadata, queueUris) = legacyView(session)
            assertEquals("Streamer One", metadata.getString(MediaMetadata.METADATA_KEY_TITLE))
            assertNull(metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_URI))
            for (key in metadata.keySet()) {
                @Suppress("DEPRECATION")
                val value = metadata.get(key)?.toString().orEmpty()
                // The artwork is a public image URL; no playlist host, path or token may show.
                assertNull(playlistMarkerIn(value), "$key holds a playlist URL")
            }
            assertTrue(queueUris.all { it == null }, "a queue item has a media URI")
        }
    }

    /**
     * What Media3 last handed the platform `MediaSession`, which System UI, the lock screen and Bluetooth read: the
     * metadata bundle and each queue item's media URI. Robolectric's platform `MediaController` is a stub that never
     * sees the session, so this reads Media3's legacy session (MediaSessionCompat) behind it.
     */
    private fun legacyView(session: MediaSession): Pair<Bundle, List<Any?>> {
        val impl =
            MediaSession::class.java
                .getDeclaredMethod("getImpl")
                .apply { isAccessible = true }
                .invoke(session)
        val stub = method(impl, "getMediaSessionLegacyStub").invoke(impl)
        val compat = method(stub, "getSessionCompat").invoke(stub)
        val compatImpl = assertNotNull(field(compat, "impl"))
        val metadata = assertNotNull(field(compatImpl, "metadata"), "no metadata for the item")
        val bundle = method(metadata, "getBundle").invoke(metadata) as Bundle
        val queue = field(compatImpl, "queue") as List<*>?
        val uris =
            queue.orEmpty().map { item ->
                val description = method(item!!, "getDescription").invoke(item)
                method(description, "getMediaUri").invoke(description)
            }
        return bundle to uris
    }

    private fun method(
        target: Any,
        name: String,
    ) = generateSequence(target.javaClass as Class<*>?) { it.superclass }
        .firstNotNullOf { c -> c.declaredMethods.firstOrNull { it.name == name && it.parameterCount == 0 } }
        .apply { isAccessible = true }

    private fun field(
        target: Any,
        name: String,
    ): Any? =
        generateSequence(target.javaClass as Class<*>?) { it.superclass }
            .firstNotNullOf { c -> c.declaredFields.firstOrNull { it.name == name } }
            .apply { isAccessible = true }
            .get(target)

    private fun playingPlayer(): Player {
        val service = controller.get()
        val player = assertNotNull(service.onGetSession(notificationController())).player
        player.play()
        assertTrue(player.playWhenReady)
        return player
    }

    private fun notificationController() = controllerInfo(0, "io.github.kemurixd.lurk")

    /** The controller Media3's notification manager connects with, as the session recognises it. */
    private fun mediaNotificationController(
        service: PlaybackService,
        uid: Int = Process.myUid(),
    ) = MediaSession.ControllerInfo.createTestOnlyControllerInfo(
        service.packageName,
        0,
        uid,
        MEDIA3_CONTROLLER_VERSION,
        MEDIA3_CONTROLLER_VERSION,
        true,
        Bundle().apply { putBoolean(NOTIFICATION_MANAGER_HINT, true) },
        false,
    )

    private fun controllerInfo(
        uid: Int,
        packageName: String,
    ) = MediaSession.ControllerInfo.createTestOnlyControllerInfo(
        packageName,
        0,
        uid,
        MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION,
        0,
        true,
        Bundle.EMPTY,
        false,
    )

    private companion object {
        const val FOREIGN_OFFSET = 1_000
        const val WAIT_NANOS = 5_000_000_000L
        const val SETTLE_ROUNDS = 20
        const val MASTER_URL = "https://usher.example.net/api/channel/hls/streamer1.m3u8?token=t&sig=s"
        const val AUDIO_URL = "https://edge.example.net/audio_only.m3u8?token=d"
        const val WEAVER_URL = "https://video-weaver.example.net/v1/playlist/720p60.m3u8?sig=w"
        const val KICK_URL = "https://abc.us-west-2.playback.live-video.net/api/video/v1/channel.xyz.m3u8?token=k"
        const val MEDIA3_CONTROLLER_VERSION = 7
        const val NOTIFICATION_MANAGER_HINT = "androidx.media3.session.MediaNotificationManager"
        val TUNING = LiveTuning(null, null, null, 1f, 1f)
        val INFO = MediaInfo("Streamer One", "Speedrunning all night", "https://img.example.net/avatar.png")

        /** What a live stream can't use: there is no previous or next item and nothing to skip through. */
        val LIVE_ONLY_HIDDEN =
            listOf(
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
            )

        val TRANSPORT =
            listOf(
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_STOP,
                Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                Player.COMMAND_GET_TIMELINE,
                Player.COMMAND_GET_METADATA,
            )

        val MEDIA_COMMANDS =
            listOf(
                Player.COMMAND_SET_MEDIA_ITEM,
                Player.COMMAND_CHANGE_MEDIA_ITEMS,
                Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS,
                Player.COMMAND_SET_PLAYLIST_METADATA,
                Player.COMMAND_PREPARE,
            )
    }
}
