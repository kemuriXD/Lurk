package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.test.core.app.ApplicationProvider
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame

/** The notification of a live stream, whose playlist comes anew every second or two. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = Application::class)
class QuietNotificationTest {
    private val stream = Stream()
    private val service by lazy { Robolectric.buildService(PlaybackService::class.java).create() }
    private val manager =
        ApplicationProvider.getApplicationContext<Context>().getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        startKoin {
            modules(
                module {
                    single { CurrentSession() }
                    single { PlayerStatsPublisher() }
                },
            )
        }
        val session = assertNotNull(service.get().onGetSession(anyController()))
        session.player = stream
        service.get().addSession(session)
        settle()
        stream.change { it.copy(item = item("Streamer One"), isPlaying = true, state = Player.STATE_READY) }
        settle()
    }

    @After
    fun tearDown() {
        service.destroy()
        stopKoin()
    }

    @Test
    fun twentyPlaylistsInARowGiveNoNewNotification() {
        val first = assertNotNull(shown())

        repeat(20) {
            stream.change { now -> now.copy(playlist = now.playlist + 1) }
            settle()
        }

        assertSame(first, shown())
        assertFalse(shadowOf(service.get()).isForegroundStopped)
    }

    @Test
    fun pauseAndPlayEachGiveOne() {
        assertNew { it.copy(isPlaying = false) }
        assertNew { it.copy(isPlaying = true) }
    }

    @Test
    fun anotherChannelTitleOrPictureGivesOne() {
        assertNew { it.copy(item = item("Streamer Two")) }
        assertNew { it.copy(item = item("Streamer Two", title = "Cooking now")) }
        assertNew { it.copy(item = item("Streamer Two", title = "Cooking now", picture = picture())) }
    }

    @Test
    fun aPictureThatLoadsLateIsStillShown() {
        stream.change { it.copy(item = item("Streamer One", picture = picture())) }

        val end = System.nanoTime() + WAIT_NANOS
        while (shown()?.getLargeIcon() == null) {
            check(System.nanoTime() < end) { "the picture never showed" }
            stream.change { now -> now.copy(playlist = now.playlist + 1) }
            settle()
        }
    }

    @Test
    fun theEndOfTheStreamGivesOne() {
        assertNew { it.copy(state = Player.STATE_ENDED) }
    }

    @Test
    fun aClosedStreamTakesItsNotificationAndTheSameOneAgainBringsItBack() {
        stream.change { it.copy(item = null, state = Player.STATE_IDLE) }
        settle()
        assertNull(shown())

        stream.change { it.copy(item = item("Streamer One"), state = Player.STATE_READY) }
        settle()
        assertNotNull(shown())
    }

    @Test
    fun oneThatFailedOrWasNeverBuiltIsTriedAgain() {
        val quiet = QuietNotification(DefaultMediaNotificationProvider.Builder(service.get()).build())
        var asked = 0
        val fails: () -> ListenableFuture<Void?> = {
            asked++
            Futures.immediateFailedFuture(IllegalStateException())
        }
        val buildsNothing: () -> ListenableFuture<Void?> = {
            asked++
            Futures.immediateVoidFuture()
        }

        listOf(fails, fails, buildsNothing, buildsNothing).forEach { quiet.update(stream, true, it) }

        assertEquals(4, asked)
    }

    private fun assertNew(change: (Now) -> Now) {
        val before = assertNotNull(shown())
        stream.change(change)
        settle()
        val after = assertNotNull(shown())
        assertNotSame(before, after)

        stream.change { now -> now.copy(playlist = now.playlist + 1) }
        settle()
        assertSame(after, shown(), "the next playlist gave another")
    }

    private fun shown(): Notification? =
        shadowOf(manager).getNotification(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)

    private fun settle() {
        repeat(SETTLE_ROUNDS) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
    }

    private fun picture(): Uri {
        val file = File.createTempFile("picture", ".png").apply { deleteOnExit() }
        file.outputStream().use {
            Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return Uri.fromFile(file)
    }

    private fun item(
        channel: String,
        title: String = "Speedrunning all night",
        picture: Uri? = null,
    ): MediaItem {
        val metadata =
            MediaMetadata
                .Builder()
                .setTitle(channel)
                .setArtist(title)
                .setArtworkUri(picture)
                .build()
        return MediaItem
            .Builder()
            .setMediaId("live")
            .setMediaMetadata(metadata)
            .build()
    }

    private fun anyController() =
        MediaSession.ControllerInfo.createTestOnlyControllerInfo(
            "io.github.kemurixd.lurk",
            0,
            0,
            MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION,
            0,
            true,
            android.os.Bundle.EMPTY,
            false,
        )

    private data class Now(
        val item: MediaItem? = null,
        val isPlaying: Boolean = false,
        val state: Int = Player.STATE_READY,
        /** Counts the playlists that came. */
        val playlist: Int = 0,
    )

    private class Stream : SimpleBasePlayer(Looper.getMainLooper()) {
        private var now = Now(state = STATE_IDLE)
        private val everything =
            Player.Commands
                .Builder()
                .addAllCommands()
                .build()

        fun change(to: (Now) -> Now) {
            now = to(now)
            invalidateState()
        }

        override fun getState(): State =
            State
                .Builder()
                .setAvailableCommands(everything)
                .setPlayWhenReady(now.isPlaying, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(now.state)
                .setPlaylist(listOfNotNull(now.item?.let(::live)))
                .build()

        private fun live(item: MediaItem) =
            MediaItemData
                .Builder("live")
                .setMediaItem(item)
                .setIsDynamic(true)
                .setIsSeekable(true)
                .setDurationUs(30 * C.MICROS_PER_SECOND)
                .setPositionInFirstPeriodUs(now.playlist * 2 * C.MICROS_PER_SECOND)
                .setLiveConfiguration(MediaItem.LiveConfiguration.UNSET)
                .build()

        override fun handleRelease(): ListenableFuture<*> = Futures.immediateVoidFuture()
    }

    private companion object {
        const val WAIT_NANOS = 5_000_000_000L
        const val SETTLE_ROUNDS = 20
    }
}
