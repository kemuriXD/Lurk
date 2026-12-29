package io.github.kemurixd.lurk.apple

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val TWITCH = "https://usher.example/api/channel/hls/somechannel.m3u8?sig=signature1&token=token1"
private const val WEAVER = "https://video-weaver.example/v1/playlist/720p60.m3u8"

/** The playlists are recorded ones, shortened, with made-up names and addresses. */
class ApplePlaylistTest {
    @Test
    fun aTwitchPlaylistDeclaresItsRealPiecesOnly() {
        val recorded =
            """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:6
            #EXT-X-MEDIA-SEQUENCE:1000
            #EXT-X-TWITCH-LIVE-SEQUENCE:1000
            #EXT-X-TWITCH-ELAPSED-SECS:600.000
            #EXT-X-DATERANGE:ID="source-1",CLASS="twitch-stream-source",START-DATE="2026-11-07T16:20:28.531Z",END-ON-NEXT=YES
            #EXT-X-PROGRAM-DATE-TIME:2026-11-07T16:20:28.531Z
            #EXTINF:2.000,live
            https://video-edge.example/v1/segment/1000.ts
            #EXT-X-PROGRAM-DATE-TIME:2026-11-07T16:20:30.531Z
            #EXTINF:2.002,live
            https://video-edge.example/v1/segment/1001.ts
            #EXT-X-TWITCH-PREFETCH:https://video-edge.example/v1/segment/1002.ts
            #EXT-X-TWITCH-PREFETCH:https://video-edge.example/v1/segment/1003.ts

            """.trimIndent()

        val expected =
            recorded
                .replace("TARGETDURATION:6", "TARGETDURATION:2")
                .lines()
                .filterNot { "PREFETCH" in it }
                .joinToString("\n")
        assertEquals(expected, applePlaylist(recorded, WEAVER))
    }

    @Test
    fun aKickPlaylistLosesItsAnnouncedPiecesToo() {
        val recorded =
            """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:6
            #EXT-X-MEDIA-SEQUENCE:500
            #EXT-X-NET-LIVE-VIDEO-LIVE-SEQUENCE:500
            #EXT-X-NET-LIVE-VIDEO-ELAPSED-SECS:1000.000
            #EXT-X-NET-LIVE-VIDEO-TOTAL-SECS:1032.000
            #EXT-X-PROGRAM-DATE-TIME:2026-11-07T16:20:28.531Z
            #EXTINF:2.000,live
            https://pieces.example/v1/segment/500.ts
            #EXT-X-PREFETCH:https://pieces.example/v1/segment/501.ts
            #EXT-X-PREFETCH:https://pieces.example/v1/segment/502.ts
            """.trimIndent()

        assertEquals(
            """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:2
            #EXT-X-MEDIA-SEQUENCE:500
            #EXT-X-NET-LIVE-VIDEO-LIVE-SEQUENCE:500
            #EXT-X-NET-LIVE-VIDEO-ELAPSED-SECS:1000.000
            #EXT-X-NET-LIVE-VIDEO-TOTAL-SECS:1032.000
            #EXT-X-PROGRAM-DATE-TIME:2026-11-07T16:20:28.531Z
            #EXTINF:2.000,live
            https://pieces.example/v1/segment/500.ts
            """.trimIndent(),
            applePlaylist(recorded, "https://kick.example/a.m3u8"),
        )
    }

    @Test
    fun theLongestPieceIsRoundedToTheNearestSecond() {
        fun declared(vararg pieces: String) =
            applePlaylist(
                "#EXTM3U\n#EXT-X-TARGETDURATION:9\n" +
                    pieces.joinToString("") { "#EXTINF:$it,\nhttps://a.example/$it.ts\n" },
                WEAVER,
            ).lines()[1]

        assertEquals("#EXT-X-TARGETDURATION:4", declared("2.0", "4.4", "3"))
        assertEquals("#EXT-X-TARGETDURATION:3", declared("2.5"))
        assertEquals("#EXT-X-TARGETDURATION:1", declared("0.2"))
        assertEquals("#EXT-X-TARGETDURATION:9", declared(), "without a piece there is nothing to go by")
    }

    @Test
    fun aMasterSendsEveryPlaylistThroughTheApp() {
        val recorded =
            """
            #EXTM3U
            #EXT-X-SESSION-DATA:DATA-ID="NODE",VALUE="video-edge.example"
            #EXT-X-MEDIA:TYPE=VIDEO,GROUP-ID="720p60",NAME="720p60",AUTOSELECT=YES,DEFAULT=YES
            #EXT-X-STREAM-INF:BANDWIDTH=3422999,RESOLUTION=1280x720,CODECS="avc1.4D401F,mp4a.40.2",VIDEO="720p60"
            https://video-weaver.example/v1/playlist/720p60.m3u8?key=a%2Fb
            #EXT-X-STREAM-INF:BANDWIDTH=1427999,RESOLUTION=852x480,CODECS="avc1.4D401F,mp4a.40.2"
            480p30.m3u8
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subtitles",NAME="English",LANGUAGE="en",URI="https://words.example/en.m3u8"
            #EXT-X-I-FRAME-STREAM-INF:BANDWIDTH=100000,URI="/still.m3u8"
            """.trimIndent()

        assertEquals(
            """
            #EXTM3U
            #EXT-X-SESSION-DATA:DATA-ID="NODE",VALUE="video-edge.example"
            #EXT-X-MEDIA:TYPE=VIDEO,GROUP-ID="720p60",NAME="720p60",AUTOSELECT=YES,DEFAULT=YES
            #EXT-X-STREAM-INF:BANDWIDTH=3422999,RESOLUTION=1280x720,CODECS="avc1.4D401F,mp4a.40.2",VIDEO="720p60"
            lurkhls://video-weaver.example/v1/playlist/720p60.m3u8?key=a%2Fb
            #EXT-X-STREAM-INF:BANDWIDTH=1427999,RESOLUTION=852x480,CODECS="avc1.4D401F,mp4a.40.2"
            lurkhls://usher.example/api/channel/hls/480p30.m3u8
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subtitles",NAME="English",LANGUAGE="en",URI="lurkhls://words.example/en.m3u8"
            #EXT-X-I-FRAME-STREAM-INF:BANDWIDTH=100000,URI="lurkhls://usher.example/still.m3u8"
            """.trimIndent(),
            applePlaylist(recorded, TWITCH),
        )
    }

    @Test
    fun piecesMapsAndKeysGetTheirFullAddress() {
        val text =
            """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="../key?id=1",IV=0x1
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:2.0,
            /a/1.mp4
            #EXTINF:2.0,
            2.mp4?x=1
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://key.example/1"
            """.trimIndent()

        assertEquals(
            """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://video-weaver.example/v1/key?id=1",IV=0x1
            #EXT-X-MAP:URI="https://video-weaver.example/v1/playlist/init.mp4"
            #EXTINF:2.0,
            https://video-weaver.example/a/1.mp4
            #EXTINF:2.0,
            https://video-weaver.example/v1/playlist/2.mp4?x=1
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://key.example/1"
            """.trimIndent(),
            applePlaylist(text, WEAVER),
        )
    }

    @Test
    fun lineEndsStayAsTheyAre() {
        val text = "#EXTM3U\r\n#EXTINF:2.0,\r\nhttps://a.example/1.ts\r\n"

        assertEquals(text, applePlaylist(text, WEAVER))
    }

    @Test
    fun anAddressSurvivesTheWayToThePlayerAndBack() {
        for (address in listOf(TWITCH, "http://10.0.0.2:8080/live/somechannel.m3u8?a=b")) {
            val hidden = playerAddress(address)

            assertEquals("lurkhls", hidden.substringBefore("://"))
            assertEquals(address, realAddress(hidden))
        }
        assertNull(realAddress(TWITCH), "only what the player was given")
    }

    @Test
    fun theUsualPieceIsTheMiddleOne() {
        assertEquals(2.seconds, typicalPiece("#EXTM3U\n#EXTINF:2.0,\na\n#EXTINF:0.4,\nb\n#EXTINF:6.0,\nc\n"))
        assertNull(typicalPiece("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\na.m3u8\n"))
    }

    @Test
    fun theNewestPieceEndsItsLengthAfterItsDate() {
        val text =
            """
            #EXTM3U
            #EXT-X-PROGRAM-DATE-TIME:2026-11-07T16:20:28.500Z
            #EXTINF:2.000,live
            https://a.example/1.ts
            #EXTINF:2.000,live
            #EXT-X-PROGRAM-DATE-TIME:2026-11-07T16:20:31.000Z
            https://a.example/2.ts
            #EXT-X-TWITCH-PREFETCH:https://a.example/3.ts
            """.trimIndent()

        assertEquals(Instant.parse("2026-11-07T16:20:33Z"), newestEnd(text))
        assertEquals(Instant.parse("2026-11-07T16:20:33Z"), newestEnd(text.replace("\n", "\r\n")))
    }

    @Test
    fun piecesWithoutADateFollowTheOneBefore() {
        val text =
            "#EXTM3U\n#EXTINF:2.0,\na\n#EXT-X-PROGRAM-DATE-TIME:2026-11-07T17:20:28+01:00\n#EXTINF:2.0,\nb\n" +
                "#EXTINF:1.5,\nc\n#EXT-X-DISCONTINUITY\n#EXTINF:2.0,\nd\n#EXTINF:2.0,\n"

        assertEquals(Instant.parse("2026-11-07T16:20:33.5Z"), newestEnd(text))
    }

    @Test
    fun withoutAReadableDateTheEndIsUnknown() {
        assertNull(newestEnd("#EXTM3U\n#EXTINF:2.0,\na\n"))
        assertNull(newestEnd("#EXTM3U\n#EXT-X-PROGRAM-DATE-TIME:yesterday\n#EXTINF:2.0,\na\n"))
        assertNull(newestEnd("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\na.m3u8\n"))
    }
}
