package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.feature.browse.RefreshStyle
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import io.github.kemurixd.lurk.feature.chat.ChatViewModel
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.PlayerEngine
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchView
import io.github.kemurixd.lurk.feature.testing.testStream
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val BLOCK_PAGE =
    """<!DOCTYPE html><html><head><title>Just a moment...</title></head>""" +
        """<body><script src="/cdn-cgi/challenge-platform/h/b/orchestrate/chl_page/v1"></script></body></html>"""

private const val TWITCH_MASTER = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000000\nhttps://playback.example/video.m3u8\n"

private const val PLAYBACK_TOKEN =
    """{"data":{"streamPlaybackAccessToken":{"value":"{}","signature":"signature1"}}}"""

private const val TWITCH_MASTER_PATH = "/api/channel/hls/somechannel.m3u8"

/** A limit on real time, far above what ending a job takes. */
private val REAL_WAIT = 10.seconds

private val A_MOMENT = 100.milliseconds

private val WATCHED = testStream(Platform.KICK, login = "somechannel")

@Suppress("MagicNumber", "TooManyFunctions")
@OptIn(ExperimentalCoroutinesApi::class)
class LurkCoreTest {
    private val player = FakeApplePlayer()

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun closeStopsRunningWork() =
        runTest {
            var requests = 0
            val core =
                testCore(realSettings = true) {
                    requests++
                    awaitCancellation()
                }
            val state = core.topLive().state
            core.spotlight()
            core.watch()
            val seen = mutableListOf<TopLiveUiState>()
            val collector = backgroundScope.launch { state.collect { seen += it } }
            runCurrent()
            assertTrue(collector.isActive)
            assertTrue(seen.isNotEmpty())
            assertTrue(requests > 0, "the first pages should be loading")
            assertEquals(4, core.jobs.size)

            core.close()
            // The saved settings are read on a real thread, so a job caught at that may take a moment to end.
            withContext(Dispatchers.Default) { withTimeoutOrNull(REAL_WAIT) { core.jobs.joinAll() } }
            runCurrent()

            assertTrue(core.jobs.all { it.isCompleted }, "still running: ${core.jobs.filterNot { it.isCompleted }}")
            assertTrue(collector.isCompleted, "the collector should have ended")
        }

    @Test
    fun watchingReachesThePlayer() =
        runTest {
            val core = testCore(reply = kickIsLive)
            core.player.attach(player)

            core.watch().onIntent(WatchIntent.Open(WATCHED))
            runCurrent()
            assertEquals(playerAddress(KICK_MASTER_URL), player.loads.single().address)
            core.player.onState(player.loads.single().id, ApplePlayerState.PLAYING)
            runCurrent()
            assertEquals(
                WatchView.PLAYING,
                core
                    .watch()
                    .state.value.view,
            )

            core.watch().onIntent(WatchIntent.AppLeft)
            runCurrent()
            assertEquals("pause", player.calls.last())
            core.close()
        }

    /** The usual delay on Apple must not offer the way back to live, nor jump there. */
    @Test
    fun theUsualDelayIsNotBehind() =
        runTest {
            val core = testCore(reply = kickIsLive)
            core.player.attach(player)
            core.watch().onIntent(WatchIntent.Open(WATCHED))
            runCurrent()
            val id = player.loads.single().id
            core.player.onState(id, ApplePlayerState.PLAYING)
            core.player.playlist(id, playerAddress(KICK_MEDIA_URL))

            core.player.onDelay(id, 10.9)
            runCurrent()
            assertFalse(
                core
                    .watch()
                    .state.value.backToLive,
            )
            assertFalse("seekToLive" in player.calls)
            core.player.onDelay(id, 20.0)
            runCurrent()
            assertTrue(
                core
                    .watch()
                    .state.value.backToLive,
            )
            core.close()
        }

    /** Its dates are a minute old, though the pieces come on time: it is live all the same, until it is paused. */
    @Test
    fun aStreamWithLateDatesIsNotBehind() =
        runTest {
            val core =
                testCore { request ->
                    if (request.url.toString() == KICK_MEDIA_URL) {
                        respondPieces(end = Clock.System.now() - 60.seconds)
                    } else {
                        kickIsLive(request)
                    }
                }
            val watch = core.watch()
            core.player.attach(player)
            watch.onIntent(WatchIntent.Open(WATCHED))
            runCurrent()
            val id = player.loads.single().id
            core.player.onState(id, ApplePlayerState.PLAYING)
            core.player.playlist(id, playerAddress(KICK_MEDIA_URL))

            core.player.onDelay(id, 70.3)
            runCurrent()
            assertFalse(watch.state.value.backToLive)
            watch.onIntent(WatchIntent.BackToLive)
            runCurrent()
            assertFalse("seekToLive" in player.calls, "it is there already")

            // Played on after half a minute.
            core.player.onDelay(id, 100.3)
            runCurrent()
            assertTrue(watch.state.value.backToLive)
            watch.onIntent(WatchIntent.BackToLive)
            runCurrent()
            core.player.onDelay(id, 70.3)
            runCurrent()
            assertFalse(watch.state.value.backToLive)

            watch.onIntent(WatchIntent.AppLeft)
            runCurrent()
            watch.onIntent(WatchIntent.AppReturned)
            runCurrent()
            core.player.onState(id, ApplePlayerState.PLAYING)
            repeat(3) {
                core.player.onDelay(id, 70.3 + it / 100.0)
                runCurrent()
            }
            assertFalse(watch.state.value.backToLive)
            assertEquals(2, player.calls.count { it == "seekToLive" }, "once from the button, once on the return")
            core.close()
        }

    @Test
    fun closeUnloadsThePlayerOnceAndEndsTheStream() =
        runTest {
            val core = testCore(reply = kickIsLive)
            core.player.attach(player)
            core.watch().onIntent(WatchIntent.Open(WATCHED))
            runCurrent()
            assertTrue(player.loads.isNotEmpty())

            core.close()
            assertEquals(1, player.calls.count { it == "unload" }, "at once, not in a moment")
            core.close()
            runCurrent()

            assertEquals(1, player.calls.count { it == "unload" })
            assertEquals(EngineState.Idle, core.player.state.value)
            assertTrue(core.jobs.all { it.isCompleted }, "the stream's session should have ended")
        }

    @Test
    fun aStreamIsAskedForInH264Only() =
        runTest {
            var master: Url? = null
            val core =
                testCore { request ->
                    if (request.url.encodedPath == TWITCH_MASTER_PATH) {
                        master = request.url
                        respond(TWITCH_MASTER)
                    } else {
                        respondJson(PLAYBACK_TOKEN)
                    }
                }

            core.watch().onIntent(WatchIntent.Open(testStream(Platform.TWITCH, login = "somechannel")))
            runCurrent()

            assertEquals("h264", master?.parameters?.get("supported_codecs"))
            core.close()
        }

    @Test
    fun blockedWithoutAWebViewFailsAtOnce() =
        runTest {
            var requests = 0
            val core =
                testCore { request ->
                    // The page that says so also asks for other channels.
                    if ("somechannel" in request.url.toString()) requests++
                    respond(BLOCK_PAGE, HttpStatusCode.Forbidden, headersOf(HttpHeaders.ContentType, "text/html"))
                }

            core.watch().onIntent(WatchIntent.Open(WATCHED))
            runCurrent()

            assertEquals(
                WatchView.WONT_PLAY,
                core
                    .watch()
                    .state.value.view,
            )
            assertEquals(1, requests)
            core.close()
        }

    @Test
    fun everyScreenIsTheSameUntilClosed() =
        runTest {
            val core = testCore { awaitCancellation() }

            assertSame(core.topLive(), core.topLive())
            assertSame(core.spotlight(), core.spotlight())
            assertSame(core.watch(), core.watch())
            assertSame<PlayerEngine>(core.player, core.koin.get())
            core.close()
        }

    /** Nothing shows chat yet, so a stream must not connect to it. */
    @Test
    fun chatIsReadyButWaitsForSomebodyToLook() =
        runTest {
            val asked = mutableListOf<String>()
            val core =
                testCore {
                    asked += it.url.toString()
                    kickIsLive(it)
                }
            core.watch().onIntent(WatchIntent.Open(WATCHED))
            runCurrent()
            val chat = core.koin.get<ChatViewModel>()
            runCurrent()
            assertEquals(
                WATCHED.channel,
                chat.state.value.channel,
            )
            assertTrue(asked.none { "7tv" in it || "emotes" in it || "messages" in it }, "$asked")
            core.close()
        }

    @Test
    fun theTvKeepsPlacesAndItsControlsLonger() =
        runTest {
            for ((tv, style) in listOf(false to RefreshStyle.NEW_ORDER, true to RefreshStyle.SAME_PLACES)) {
                val stay = if (tv) 5.seconds else 3.seconds
                val core = testCore(tv = tv, reply = kickIsLive)
                assertEquals(style, core.koin.get<RefreshStyle>())
                core.player.attach(player)
                core.watch().onIntent(WatchIntent.Open(WATCHED))
                runCurrent()
                core.player.onState(player.loads.last().id, ApplePlayerState.PLAYING)
                runCurrent()

                assertTrue(controlsAfter(core, stay - A_MOMENT))
                assertFalse(controlsAfter(core, A_MOMENT * 2))
                core.close()
            }
        }

    private fun TestScope.controlsAfter(
        core: LurkCore,
        time: Duration,
    ): Boolean {
        advanceTimeBy(time)
        return core
            .watch()
            .state.value.controls
    }

    @Test
    fun theNetworkIsWatchedUntilClosed() =
        runTest {
            val monitor = FakePathMonitor()
            val core = testCore(monitor = monitor) { awaitCancellation() }
            val network = core.koin.get<NetworkStatus>()

            monitor.answer(false, false)
            assertFalse(network.isOnline.value)
            core.close()

            assertEquals(1, monitor.cancels)
        }

    @Test
    fun aNewCoreWorksAfterTheOldOneClosed() =
        runTest {
            val old = testCore { awaitCancellation() }
            old.watch()
            old.close()
            val core = testCore(reply = kickIsLive)
            core.player.attach(player)

            core.watch().onIntent(WatchIntent.Open(WATCHED))
            runCurrent()

            assertEquals(1, player.loads.size)
            core.close()
        }
}
