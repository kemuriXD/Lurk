package io.github.kemurixd.lurk.android.common.app.player

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import io.github.kemurixd.lurk.playback.LiveTuning
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class LiveTunerTest {
    /** What HLS hands the player for a media item without live settings: the playlist's target, no catch-up. */
    private val playlistDefault =
        MediaItem.LiveConfiguration
            .Builder()
            .setTargetOffsetMs(6_000)
            .setMinPlaybackSpeed(1f)
            .setMaxPlaybackSpeed(1f)
            .build()

    private val lowLatency = LiveTuning(5.seconds, 4.seconds, 11.seconds, 0.97f, 1.05f)
    private val off = LiveTuning(null, null, null, 1f, 1f)

    @Test
    fun tuningAfterPrepareTurnsCatchUpOn() {
        val tuner = LiveTuner()
        tuner.setLiveConfiguration(playlistDefault)
        assertEquals(C.TIME_UNSET, tuner.targetLiveOffsetUs)

        tuner.tune(lowLatency)

        assertEquals(5_000_000, tuner.targetLiveOffsetUs)
    }

    @Test
    fun tuningSurvivesThePlayersNextConfiguration() {
        val tuner = LiveTuner()
        tuner.tune(lowLatency)

        tuner.setLiveConfiguration(playlistDefault)

        assertEquals(5_000_000, tuner.targetLiveOffsetUs)
    }

    @Test
    fun tuningOffReturnsToThePlaylistWithoutCatchUp() {
        val tuner = LiveTuner()
        tuner.setLiveConfiguration(playlistDefault)
        tuner.tune(lowLatency)
        assertEquals(5_000_000, tuner.targetLiveOffsetUs)

        tuner.tune(off)

        assertEquals(C.TIME_UNSET, tuner.targetLiveOffsetUs)
    }

    @Test
    fun mergeKeepsThePlaylistTargetWhenTheTuningHasNone() {
        val merged = merge(playlistDefault, LiveTuning(null, null, null, 0.97f, 1.05f))

        assertEquals(6_000, merged.targetOffsetMs)
        assertEquals(0.97f, merged.minPlaybackSpeed)
        assertEquals(1.05f, merged.maxPlaybackSpeed)
    }

    @Test
    fun mergeTakesEveryOffsetTheTuningSets() {
        val merged = merge(playlistDefault, lowLatency)

        assertEquals(5_000, merged.targetOffsetMs)
        assertEquals(4_000, merged.minOffsetMs)
        assertEquals(11_000, merged.maxOffsetMs)
    }

    @Test
    fun retuneDropsTheOverrideOfAnEarlierSeek() {
        // A seek to a position makes the player override the target with that position's offset; the next tuning
        // (a stall back-off, say) must still move the target.
        val tuner = LiveTuner()
        tuner.setLiveConfiguration(playlistDefault)
        tuner.tune(lowLatency)
        tuner.setTargetLiveOffsetOverrideUs(5_400_000)
        assertEquals(5_400_000, tuner.targetLiveOffsetUs)

        tuner.tune(lowLatency.copy(targetOffset = 7.seconds))

        assertEquals(7_000_000, tuner.targetLiveOffsetUs)
    }

    @Test
    fun aTargetNearerThanTheStreamAllowsIsRaised() {
        val tuner = LiveTuner()
        tuner.setLiveConfiguration(playlistDefault)
        tuner.tune(lowLatency)

        tuner.keepBehind(14.seconds)
        assertEquals(14_000_000, tuner.targetLiveOffsetUs)
        assertEquals(14.seconds, tuner.target)

        // Another tuning and another window change nothing about that.
        tuner.tune(lowLatency.copy(targetOffset = 7.seconds))
        assertEquals(14_000_000, tuner.targetLiveOffsetUs)
        tuner.setLiveConfiguration(playlistDefault)
        assertEquals(14_000_000, tuner.targetLiveOffsetUs)

        tuner.keepBehind(6.seconds)
        assertEquals(7_000_000, tuner.targetLiveOffsetUs)
    }

    @Test
    fun aRaisedTargetKeepsItsRoom() {
        // The same distance to the furthest allowed as before, so the player can still give way on a bad connection.
        val raised = lowLatency.notNearerThan(14.seconds)

        assertEquals(LiveTuning(14.seconds, 14.seconds, 20.seconds, 0.97f, 1.05f), raised)
    }

    @Test
    fun withoutATargetTheStreamsLimitChangesNothing() {
        val tuner = LiveTuner()
        tuner.setLiveConfiguration(playlistDefault)
        tuner.tune(off)

        tuner.keepBehind(14.seconds)

        assertNull(tuner.target)
        assertEquals(C.TIME_UNSET, tuner.targetLiveOffsetUs)
    }

    @Test
    fun livePositionIsTheTargetBehindNow() {
        // A 30 s window that started 30 s ago: 5 s behind live is 25 s into it.
        assertEquals(25_000, livePositionMs(now = 100_000, start = 70_000, duration = 30_000, 5.seconds, GAP))
    }

    @Test
    fun livePositionStaysASegmentShortOfTheEdge() {
        // Never on the very edge, where there is nothing left to buffer.
        assertEquals(28_000, livePositionMs(now = 91_000, start = 60_000, duration = 30_000, 0.seconds, GAP))
        assertEquals(0, livePositionMs(now = 100_000, start = 60_000, duration = 30_000, 60.seconds, GAP))
        assertEquals(0, livePositionMs(now = 100_000, start = 99_000, duration = 1_000, 0.seconds, GAP))
    }

    @Test
    fun livePositionNeedsAKnownWindow() {
        assertNull(livePositionMs(now = 100_000, start = C.TIME_UNSET, duration = 30_000, 5.seconds, GAP))
        assertNull(livePositionMs(now = 100_000, start = 60_000, duration = C.TIME_UNSET, 5.seconds, GAP))
    }

    private companion object {
        val GAP = 2.seconds
    }
}
