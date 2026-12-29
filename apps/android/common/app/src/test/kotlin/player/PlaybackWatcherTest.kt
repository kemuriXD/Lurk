package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlaybackWatcherTest {
    private val player = ExoPlayer.Builder(ApplicationProvider.getApplicationContext()).build()

    @After
    fun release() = player.release()

    @Test
    fun aPlayOnTheServicesPlayerReachesTheResumeCheck() {
        // Every controller's play (the app, the notification, a headset key) lands on this player.
        val plays = mutableListOf<Pair<Boolean, Int>>()
        val watcher =
            PlaybackWatcher(PlayerStatsPublisher(), { 5.seconds }) { p, playWhenReady, reason ->
                assertEquals(player, p)
                plays += playWhenReady to reason
            }
        watcher.watch(player)

        player.play()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf(true to Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST), plays)
        watcher.release()
    }

    /** The core takes the live target from them, and later than this it would throw away what has loaded. */
    @Test
    fun theFirstWindowIsPublishedAtOnce() {
        val publisher = PlayerStatsPublisher()
        val watcher = PlaybackWatcher(publisher)
        watcher.watch(player)
        shadowOf(Looper.getMainLooper()).idle()
        player.setMediaItem(MediaItem.fromUri("https://cdn.example.net/media.m3u8"))
        player.prepare()
        assertNull(publisher.stats.value)

        watcher.onTimelineChanged(player.currentTimeline, Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE)

        assertNotNull(publisher.stats.value)
        watcher.release()
    }

    /** The next stream would take its live target from them. */
    @Test
    fun theStreamBeforeIsNotReportedOnceAnotherIsOnItsWay() {
        val publisher = PlayerStatsPublisher()
        val watcher = PlaybackWatcher(publisher)
        watcher.watch(player)
        player.setMediaItem(MediaItem.fromUri("https://cdn.example.net/first.m3u8"))
        player.prepare()
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        assertNotNull(publisher.stats.value)

        watcher.expectNewItem()
        assertNull(publisher.stats.value)
        shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS)
        assertNull(publisher.stats.value)

        player.setMediaItem(MediaItem.fromUri("https://cdn.example.net/second.m3u8"))
        player.prepare()
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        assertNotNull(publisher.stats.value)
        watcher.release()
    }

    @Test
    fun playOnAnEmptyTimelineDoesNothing() {
        // Nothing loaded: there is no window to read a target from or to seek in.
        val resume = ResumeAtLive(target = { null }, segment = { null })

        resume.onPlayWhenReadyChanged(player, true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)

        assertEquals(0L, player.currentPosition)
    }
}
