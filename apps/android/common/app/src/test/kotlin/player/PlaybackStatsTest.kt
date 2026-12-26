package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.net.Uri
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlaybackStatsTest {
    private fun playlist(vararg segments: Double): HlsMediaPlaylist {
        val text =
            buildString {
                appendLine("#EXTM3U")
                appendLine("#EXT-X-TARGETDURATION:6")
                appendLine("#EXT-X-MEDIA-SEQUENCE:1")
                segments.forEachIndexed { i, d ->
                    appendLine("#EXTINF:$d,")
                    appendLine("seg$i.ts")
                }
            }
        return HlsPlaylistParser().parse(Uri.parse("https://cdn.example.net/media.m3u8"), text.byteInputStream())
            as HlsMediaPlaylist
    }

    @Test
    fun segmentIsTheMedianSegmentLength() {
        // Not the declared 6 s target duration: the segments actually cut.
        assertEquals(2.seconds, typicalSegmentOf(playlist(2.0, 2.0, 1.5, 2.0, 6.0)))
    }

    @Test
    fun noSegmentsNoLength() {
        assertNull(typicalSegmentOf(playlist()))
    }
}
