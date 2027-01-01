package io.github.kemurixd.lurk.feature.player

import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.testing.testChannel
import io.github.kemurixd.lurk.feature.testing.testStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class WatchViewModelTest {
    private val store = ViewModelStore()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.screen(controlsStay: () -> Duration = { 3.seconds }) = WatchRig(this, store, controlsStay)

    // What is on screen

    @Test
    fun everyPhaseHasAView() =
        runTest {
            val screen = screen()
            assertEquals(WatchUiState(), screen.ui)

            val grant = CompletableDeferred<Unit>()
            screen.player.source.onGrant = { if (it == 0) grant.await() }
            screen.open()
            assertEquals(Phase.Resolving, screen.player.state.phase)
            assertEquals(WatchView.STARTING, screen.ui.view)

            grant.complete(Unit)
            runCurrent()
            assertEquals(Phase.Buffering, screen.player.state.phase)
            assertEquals(WatchView.STARTING, screen.ui.view)
            assertFalse(screen.ui.buffering)

            screen.player.emit(EngineState.Playing)
            assertEquals(WatchView.PLAYING, screen.ui.view)
            assertFalse(screen.ui.buffering)

            screen.player.emit(EngineState.Buffering)
            assertEquals(WatchView.PLAYING, screen.ui.view)
            assertTrue(screen.ui.buffering)

            screen.player.wait(NowPlaying.REBUFFER_GRACE)
            assertEquals(WatchView.RECONNECTING, screen.ui.view)
            assertFalse(screen.ui.buffering)

            screen.player.emit(EngineState.Paused)
            assertEquals(WatchView.PAUSED, screen.ui.view)

            screen.player.emit(EngineState.Ended)
            assertEquals(Phase.Ended, screen.player.state.phase)
            assertEquals(WatchView.ENDED, screen.ui.view)

            screen.watch()
            screen.fail()
            assertEquals(WatchView.WONT_PLAY, screen.ui.view)

            screen.player.source.next = { Outcome.Failure(LurkError.NotFound) }
            screen.open()
            assertEquals(Phase.Offline, screen.player.state.phase)
            assertEquals(WatchView.ENDED, screen.ui.view)
        }

    @Test
    fun aReloadStartsOver() =
        runTest {
            val screen = screen()
            screen.watch()

            screen.send(WatchIntent.Reload)

            assertEquals(Phase.Buffering, screen.player.state.phase)
            assertEquals(WatchView.STARTING, screen.ui.view)
            assertEquals(2, screen.player.source.calls)
        }

    @Test
    fun tryAgainPlaysAStreamThatFailed() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.fail()

            screen.send(WatchIntent.TryAgain)
            assertEquals(WatchView.STARTING, screen.ui.view)
            assertTrue(screen.start.play)

            screen.player.emit(EngineState.Playing)
            assertEquals(WatchView.PLAYING, screen.ui.view)
        }

    @Test
    fun aPauseShowsAtOnceWhateverTheStreamIsDoing() =
        runTest {
            val screen = screen()

            fun assertPaused(doing: Phase) {
                assertEquals(doing, screen.player.state.phase)
                assertEquals(WatchView.PAUSED, screen.ui.view, "$doing")
                assertFalse(screen.ui.live, "$doing")
                assertFalse(screen.ui.buffering, "$doing")
                assertFalse(screen.ui.backToLive, "$doing")
                assertTrue(screen.ui.controls, "$doing")
            }

            val grant = CompletableDeferred<Unit>()
            screen.player.source.onGrant = { if (it == 0) grant.await() }
            screen.open()
            screen.send(WatchIntent.PlayPause)
            assertPaused(Phase.Resolving)
            screen.send(WatchIntent.PlayPause)
            assertEquals(WatchView.STARTING, screen.ui.view)

            grant.complete(Unit)
            runCurrent()
            screen.send(WatchIntent.PlayPause)
            assertPaused(Phase.Buffering)
            screen.send(WatchIntent.PlayPause)

            screen.player.emit(EngineState.Playing)
            screen.send(WatchIntent.PlayPause)
            assertPaused(Phase.Playing)
            screen.send(WatchIntent.PlayPause)

            screen.player.network.isOnline.value = false
            screen.player.emit(EngineState.Failed(EngineError.Network))
            assertEquals(WatchView.RECONNECTING, screen.ui.view)
            screen.send(WatchIntent.PlayPause)
            assertPaused(Phase.Reconnecting)
            screen.send(WatchIntent.PlayPause)
            assertEquals(WatchView.RECONNECTING, screen.ui.view)
        }

    @Test
    fun aLiftedPauseShowsAtOnceToo() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.pause()

            screen.send(WatchIntent.PlayPause)

            assertEquals(Phase.Paused, screen.player.state.phase)
            assertEquals(WatchView.PLAYING, screen.ui.view)
            assertTrue(screen.ui.live)
        }

    /** A busy main thread hands on several presses at once, before the first of them has been carried out. */
    @Test
    fun aPauseAndAPlayInTheSameMomentEndUpPlaying() =
        runTest {
            val screen = screen()
            screen.watch()
            val calls = screen.player.engine.playCalls

            screen.send(WatchIntent.PlayPause, WatchIntent.PlayPause)

            assertEquals(WatchView.PLAYING, screen.ui.view)
            assertEquals(calls + 1, screen.player.engine.playCalls)

            screen.send(WatchIntent.PlayPause, WatchIntent.PlayPause, WatchIntent.PlayPause)
            assertEquals(WatchView.PAUSED, screen.ui.view)
        }

    /** The player tells of the pause only after the viewer has pressed play again. */
    @Test
    fun aLateReportOfThePauseDoesNotUndoThePlayAfterIt() =
        runTest {
            val screen = screen()
            screen.watch()

            screen.send(WatchIntent.PlayPause)
            screen.player.engine.emit(EngineState.Paused)
            screen.send(WatchIntent.PlayPause)
            screen.player.emit(EngineState.Playing)

            assertEquals(WatchView.PLAYING, screen.ui.view)
        }

    @Test
    fun playPauseDoesNothingOnceItIsOver() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.fail()

            screen.send(WatchIntent.PlayPause, WatchIntent.BackToLive)

            assertEquals(WatchView.WONT_PLAY, screen.ui.view)
            assertEquals(1, screen.player.source.calls)
        }

    @Test
    fun fallingBehindTurnsTheDotGreyAndOffersLive() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.player.loadMedia()
            assertTrue(screen.ui.live)
            assertFalse(screen.ui.backToLive)

            screen.player.engine.stats.value = stats(latency = 20.seconds)
            runCurrent()
            assertEquals(WatchView.PLAYING, screen.ui.view)
            assertFalse(screen.ui.live)
            assertTrue(screen.ui.backToLive)

            screen.send(WatchIntent.BackToLive)
            screen.player.engine.stats.value = stats(latency = 5.seconds)
            screen.player.emit(EngineState.Playing)
            assertEquals(1, screen.player.engine.seekToLiveCalls)
            assertEquals(0, screen.player.engine.playCalls)
            assertTrue(screen.ui.live)
            assertFalse(screen.ui.backToLive)
        }

    /** Play goes to live by itself, so there is nothing to offer, neither before nor after it. */
    @Test
    fun aPauseTurnsTheDotGreyAndOffersNothing() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.player.loadMedia()
            screen.player.engine.stats.value = stats(latency = 20.seconds)
            runCurrent()
            assertTrue(screen.ui.backToLive)

            screen.pause()
            screen.player.engine.stats.value = stats(latency = 45.seconds)
            runCurrent()
            assertFalse(screen.ui.live)
            assertFalse(screen.ui.backToLive)

            screen.send(WatchIntent.PlayPause)
            assertEquals(WatchView.PLAYING, screen.ui.view)
            assertTrue(screen.ui.live)
            assertFalse(screen.ui.backToLive)
        }

    @Test
    fun nothingIsLiveOnceItIsOver() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.fail()

            assertFalse(screen.ui.live)
            assertFalse(screen.ui.backToLive)
        }

    // The controls

    @Test
    fun controlsHideAfterAWhile() = runTest { assertControlsHideAfter(3.seconds) }

    @Test
    fun controlsHideLaterOnTv() = runTest { assertControlsHideAfter(5.seconds) }

    private fun TestScope.assertControlsHideAfter(stay: Duration) {
        val screen = screen { stay }
        screen.open()
        screen.player.wait(8.seconds)
        assertTrue(screen.ui.controls, "they stay until there is a picture")

        screen.player.emit(EngineState.Playing)
        screen.player.wait(stay - 1.milliseconds)
        assertTrue(screen.ui.controls)
        screen.player.wait(1.milliseconds)
        assertFalse(screen.ui.controls)
    }

    /** TalkBack can be switched on while a stream plays. */
    @Test
    fun howLongControlsStayIsAskedEachTime() =
        runTest {
            var stay = 3.seconds
            val screen = screen { stay }
            screen.watch()
            screen.player.wait(3.seconds)
            assertFalse(screen.ui.controls)

            stay = 10.seconds
            screen.send(WatchIntent.Press)
            screen.player.wait(10.seconds - 1.milliseconds)
            assertTrue(screen.ui.controls)
            screen.player.wait(1.milliseconds)
            assertFalse(screen.ui.controls)
        }

    /** With VoiceOver they never go by themselves. Hiding them by hand works, and so does the usual time afterwards. */
    @Test
    fun controlsWithoutALimitStayUntilTheyAreHidden() =
        runTest {
            var stay = Duration.INFINITE
            val screen = screen { stay }
            screen.watch()
            screen.player.wait(60.minutes)
            assertTrue(screen.ui.controls)
            screen.send(WatchIntent.Tap)
            assertFalse(screen.ui.controls)
            screen.send(WatchIntent.Tap)
            screen.player.wait(60.minutes)
            assertTrue(screen.ui.controls)

            stay = 3.seconds
            screen.send(WatchIntent.Press)
            screen.player.wait(3.seconds)
            assertFalse(screen.ui.controls)
        }

    @Test
    fun controlsStayWhilePausedOrSwitching() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.player.wait(3.seconds)
            assertFalse(screen.ui.controls)

            // Not the viewer's own pause, so nothing was pressed.
            screen.player.emit(EngineState.Paused)
            assertTrue(screen.ui.controls)
            screen.player.wait(1.minutes)
            screen.send(WatchIntent.Tap)
            assertTrue(screen.ui.controls)

            screen.send(WatchIntent.PlayPause)
            screen.player.emit(EngineState.Playing)
            screen.player.wait(2.seconds)
            assertTrue(screen.ui.controls, "they count again from the end of the pause")
            screen.player.wait(1.seconds)
            assertFalse(screen.ui.controls)

            screen.send(WatchIntent.ShowSwitch(true))
            screen.player.wait(1.minutes)
            assertTrue(screen.ui.controls)
            assertTrue(screen.ui.switching)
            screen.send(WatchIntent.ShowSwitch(false))
            assertFalse(screen.ui.switching)
            screen.player.wait(2.seconds)
            assertTrue(screen.ui.controls)
            screen.player.wait(1.seconds)
            assertFalse(screen.ui.controls)
        }

    @Test
    fun theFirstPressOnlyShowsTheControls() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.player.wait(3.seconds)

            screen.send(WatchIntent.Press)

            assertTrue(screen.ui.controls)
            assertEquals(WatchView.PLAYING, screen.ui.view)
            assertEquals(0, screen.player.engine.pauseCalls)
        }

    @Test
    fun eachPressCountsAgain() =
        runTest {
            val screen = screen()
            screen.watch()
            repeat(5) {
                screen.player.wait(2.seconds)
                screen.send(WatchIntent.Press)
            }
            screen.player.wait(2.seconds)
            assertTrue(screen.ui.controls)
            screen.player.wait(1.seconds)
            assertFalse(screen.ui.controls)
        }

    @Test
    fun aTapShowsAndHidesTheControls() =
        runTest {
            val screen = screen()
            screen.watch()

            screen.send(WatchIntent.Tap)
            assertFalse(screen.ui.controls)

            screen.send(WatchIntent.Tap)
            assertTrue(screen.ui.controls)
            screen.player.wait(3.seconds)
            assertFalse(screen.ui.controls)
        }

    @Test
    fun aReconnectLeavesHiddenControlsHidden() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.player.wait(3.seconds)

            screen.player.emit(EngineState.Failed(EngineError.Network))
            assertEquals(WatchView.RECONNECTING, screen.ui.view)
            assertTrue(screen.ui.controls)
            screen.send(WatchIntent.Tap)
            assertTrue(screen.ui.controls)

            screen.player.wait(1.seconds)
            screen.player.emit(EngineState.Playing)
            assertEquals(WatchView.PLAYING, screen.ui.view)
            assertFalse(screen.ui.controls)
        }

    /** A page that is on its way out still shows the last state with a stream. */
    @Test
    fun closingBringsNoControlsUp() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.player.wait(3.seconds)

            screen.model.onIntent(WatchIntent.Close)
            assertNotNull(screen.ui.stream)
            assertFalse(screen.ui.controls)

            runCurrent()
            assertNull(screen.ui.stream)
            screen.watch()
            assertTrue(screen.ui.controls)
        }

    // Other channels

    @Test
    fun switchOffersFourOthers() =
        runTest {
            val screen = screen()
            screen.offer(s("a", 10), s("b", 50), STREAM.copy(viewers = 900), s("c", 40), s("d", 30), s("e", 20))
            screen.watch()
            assertEquals(0, screen.others.subscriptionCount.value)
            assertEquals(emptyList(), screen.offered())

            screen.send(WatchIntent.ShowSwitch(true))
            assertEquals(1, screen.others.subscriptionCount.value)
            assertEquals(listOf("b", "c", "d", "e"), screen.offered())

            screen.send(WatchIntent.ShowSwitch(false))
            assertEquals(0, screen.others.subscriptionCount.value)
            assertEquals(emptyList(), screen.offered())

            screen.fail()
            assertEquals(WatchView.WONT_PLAY, screen.ui.view)
            assertEquals(listOf("b", "c", "d", "e"), screen.offered())

            screen.watch()
            assertEquals(0, screen.others.subscriptionCount.value)
            screen.player.emit(EngineState.Ended)
            assertEquals(WatchView.ENDED, screen.ui.view)
            assertEquals(listOf("b", "c", "d", "e"), screen.offered())
        }

    @Test
    fun theSameNameOnTheOtherServiceIsAnotherChannel() =
        runTest {
            val screen = screen()
            val onKick = testStream(Platform.KICK, login = STREAM.channel.login)
            val capitals = STREAM.copy(channel = ChannelRef(Platform.TWITCH, STREAM.channel.login.uppercase()))
            screen.watch()
            screen.send(WatchIntent.ShowSwitch(true))
            screen.offer(capitals, onKick)

            assertEquals(listOf(onKick), screen.ui.switchTo)
        }

    @Test
    fun openTilesKeepTheirPlaces() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.send(WatchIntent.ShowSwitch(true))
            screen.offer()
            assertEquals(emptyList(), screen.offered())

            // One service answers before the other.
            screen.offer(s("a", 50), s("b", 40))
            assertEquals(listOf("a", "b"), screen.offered())
            screen.offer(s("c", 900), s("d", 800), s("e", 700), s("b", 60), s("a", 45))
            assertEquals(listOf("a", "b", "c", "d"), screen.offered())
            assertEquals(listOf(45L, 60L, 900L, 800L), screen.ui.switchTo.map { it.viewers })

            screen.offer(s("e", 700), s("b", 61))
            assertEquals(listOf("a", "b", "c", "d"), screen.offered())
            assertEquals(61L, screen.ui.switchTo[1].viewers)

            // The end of the stream shows the same list.
            screen.player.emit(EngineState.Ended)
            assertEquals(WatchView.ENDED, screen.ui.view)
            assertFalse(screen.ui.switching)
            assertEquals(listOf("a", "b", "c", "d"), screen.offered())

            // Opened again it is a new list.
            screen.watch()
            screen.send(WatchIntent.ShowSwitch(true))
            assertEquals(listOf("e", "b"), screen.offered())
        }

    @Test
    fun switchingPlaysTheOtherChannelAndClosesTheList() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.send(WatchIntent.ShowSwitch(true))
            screen.offer(OTHER)

            screen.send(WatchIntent.SwitchTo(OTHER))

            assertEquals(OTHER, screen.ui.stream)
            assertEquals(WatchView.STARTING, screen.ui.view)
            assertFalse(screen.ui.switching)
            assertEquals(emptyList(), screen.ui.switchTo)
            assertTrue(screen.start.play)
        }

    // The channel's details

    @Test
    fun detailsRefreshEveryMinute() =
        runTest {
            val screen = screen()
            val chess = Category(Platform.TWITCH, "1", "Chess", boxArtUrl = null)
            screen.answer(STREAM.copy(title = "First", viewers = 200, category = chess))
            screen.watch()
            screen.look()
            assertEquals("First", screen.ui.stream?.title)
            assertEquals(200, screen.ui.stream?.viewers)
            assertEquals(chess, screen.ui.stream?.category)

            screen.answer(STREAM.copy(title = "Second", viewers = 300))
            screen.player.wait(59.seconds)
            assertEquals("First", screen.ui.stream?.title)
            screen.player.wait(1.seconds)
            assertEquals("Second", screen.ui.stream?.title)
            assertEquals(300, screen.ui.stream?.viewers)
            assertEquals(2, screen.twitch.channelCalls)

            screen.twitch.channel = { Outcome.Failure(LurkError.Timeout) }
            screen.player.wait(1.minutes)
            screen.twitch.channel = { error("a bug") }
            screen.player.wait(1.minutes)
            screen.answer(live = null)
            screen.player.wait(1.minutes)
            assertEquals(5, screen.twitch.channelCalls)
            assertEquals("Second", screen.ui.stream?.title)
            assertEquals(300, screen.ui.stream?.viewers)
            assertEquals(WatchView.PLAYING, screen.ui.view)
        }

    @Test
    fun detailsAreOnlyAskedForWhileSomeoneLooks() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.player.wait(5.minutes)
            assertEquals(0, screen.twitch.channelCalls)

            val looking = screen.look()
            assertEquals(1, screen.twitch.channelCalls)
            screen.player.wait(30.seconds)
            looking.cancel()
            runCurrent()
            screen.look()
            assertEquals(1, screen.twitch.channelCalls, "it was asked for half a minute ago")
            screen.player.wait(30.seconds)
            assertEquals(2, screen.twitch.channelCalls)

            screen.send(WatchIntent.AppLeft)
            screen.player.wait(5.minutes)
            assertEquals(2, screen.twitch.channelCalls)
            screen.send(WatchIntent.AppReturned)
            assertEquals(3, screen.twitch.channelCalls)

            screen.player.emit(EngineState.Playing)
            screen.fail()
            screen.player.wait(5.minutes)
            assertEquals(3, screen.twitch.channelCalls)
        }

    @Test
    fun aLateAnswerNeverReachesTheNextChannel() =
        runTest {
            val screen = screen()
            val answer = CompletableDeferred<Unit>()
            screen.twitch.channel = { ref ->
                if (ref == STREAM.channel) answer.await()
                Outcome.Success(testChannel(ref.platform, ref.login, live = STREAM.copy(title = "of ${ref.login}")))
            }
            screen.watch()
            screen.look()
            screen.send(WatchIntent.SwitchTo(OTHER))
            answer.complete(Unit)
            runCurrent()

            assertEquals(OTHER.channel, screen.ui.stream?.channel)
            assertEquals("of ${OTHER.channel.login}", screen.ui.stream?.title)

            // Nor do the old details come along to a channel that has none yet.
            screen.twitch.channel = { Outcome.Failure(LurkError.Timeout) }
            screen.open(STREAM)
            assertEquals(STREAM, screen.ui.stream)
        }

    // Leaving, more of it in WatchLeavingTest

    @Test
    fun leavingPausesAndReturningGoesLive() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.send(WatchIntent.AppLeft)
            assertEquals(1, screen.player.engine.pauseCalls)
            screen.player.emit(EngineState.Paused)
            screen.player.wait(30.seconds)
            assertEquals(0, screen.player.engine.playCalls)

            screen.send(WatchIntent.AppReturned)
            assertEquals(1, screen.player.engine.seekToLiveCalls)
            assertEquals(1, screen.player.engine.playCalls)
            screen.player.emit(EngineState.Playing)
            assertEquals(WatchView.PLAYING, screen.ui.view)

            screen.pause()
            screen.send(WatchIntent.AppLeft)
            screen.player.wait(10.minutes)
            screen.send(WatchIntent.AppReturned)
            assertEquals(WatchView.PAUSED, screen.ui.view)
            assertEquals(2, screen.player.engine.seekToLiveCalls, "it stays paused, but at live")
            assertEquals(1, screen.player.engine.playCalls)
        }

    // The state itself

    @Test
    fun theStateIsTheLatestWithNobodyCollecting() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.look().cancel()
            screen.player.wait(10.minutes)
            screen.player.emit(EngineState.Buffering)

            screen.model.state.test {
                val first = awaitItem()
                assertEquals(WatchView.PLAYING, first.view)
                assertTrue(first.buffering)
                assertFalse(first.controls)
                assertEquals(STREAM.channel, first.stream?.channel)
            }
        }

    @Test
    fun watchStateCarriesNoPlaylistUrl() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.offer(OTHER)
            screen.send(WatchIntent.ShowSwitch(true))

            listOf("usher", "weaver", "m3u8", "token=", "sig=", "?").forEach {
                assertFalse(it in screen.ui.toString(), "$it leaked: ${screen.ui}")
            }
        }

    private fun s(
        login: String,
        viewers: Long,
    ): Stream = testStream(Platform.TWITCH, login = login, viewers = viewers, displayName = login)

    private companion object {
        val STREAM = PlayerRig.STREAM
        val OTHER = PlayerRig.OTHER
    }
}
