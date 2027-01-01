package io.github.kemurixd.lurk.playback

import io.github.kemurixd.lurk.core.model.Platform
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.time.Instant

class NewestPieceTest {
    @Test
    fun everyPlaylistSaysWhereItsNewestPieceEnds() =
        runTest {
            val rig = Rig(this)
            val stream = rig.resolve(PlaybackPrefs())
            val session = stream.session
            session.fetch(stream.masterUrl)
            assertNull(session.newest.value, "a master has no pieces")

            session.fetch(MEDIA)
            val first = assertNotNull(session.newest.value)
            assertEquals(Instant.parse("2026-11-07T16:20:56.531Z"), first.end)
            assertEquals(Instant.parse("2026-11-07T16:20:58.920Z"), first.serverTime)
            session.fetch(MEDIA)
            assertNotSame(first, session.newest.value, "the same piece again is news too")
            session.close()
        }

    /** A whole break is listed at once, so its end says nothing about the dates. */
    @Test
    fun aPlaylistWithAdsSaysNothing() =
        runTest {
            val rig = Rig(this)
            val session = rig.resolve(PlaybackPrefs()).session
            for (ads in listOf("preroll", "midroll-pod", "title-only")) {
                rig.routes.media = fixture("twitch/media-stitched-$ads.m3u8")
                session.fetch(MEDIA)
                assertNull(session.newest.value, ads)
            }
            session.close()
        }

    /** Kick dated the last piece a second too early, and the picture goes by the right date. */
    @Test
    fun kicksAreByTheCorrectedDates() =
        runTest {
            val rig = Rig(this, FakePlaybackSource(Platform.KICK, AdPolicy.UNTOUCHED))
            rig.routes.media =
                "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:500\n" +
                "#EXT-X-PROGRAM-DATE-TIME:2026-11-07T16:20:28.531Z\n" +
                "#EXTINF:3.000,live\nhttps://pieces.example/500.ts\n" +
                "#EXT-X-PROGRAM-DATE-TIME:2026-11-07T16:20:30.531Z\n" +
                "#EXTINF:2.000,live\nhttps://pieces.example/501.ts\n"
            val session = rig.resolve(PlaybackPrefs(), channel = KICK).session
            session.fetch(MEDIA)
            assertEquals(
                Instant.parse("2026-11-07T16:20:33.531Z"),
                session.newest.value?.end,
            )
            session.close()
        }
}
