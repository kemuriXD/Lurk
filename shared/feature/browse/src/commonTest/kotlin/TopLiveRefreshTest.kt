package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.core.storage.SettingsStore
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.inMemorySettingsStore
import io.github.kemurixd.lurk.feature.testing.testStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TopLiveRefreshTest {
    private val harness = BrowseTestHarness()
    private val twitch = FakeStreamingPlatform(Platform.TWITCH)
    private val kick = FakeStreamingPlatform(Platform.KICK)
    private val network = FakeNetwork()
    private val settings = inMemorySettingsStore()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(harness.dispatcher)
    }

    @AfterTest
    fun tearDown() {
        harness.store.clear()
        Dispatchers.resetMain()
    }

    private fun viewModel(
        style: RefreshStyle = RefreshStyle.NEW_ORDER,
        store: SettingsStore = settings,
    ): TopLiveViewModel =
        harness.create(TopLiveViewModel::class) {
            TopLiveViewModel(
                listOf(twitch, kick),
                TestDispatchers(harness.dispatcher),
                network,
                store,
                style,
                harness.dispatcher.scheduler.timeSource,
            )
        }

    private fun s(
        login: String,
        viewers: Long,
        platform: Platform = Platform.TWITCH,
    ): Stream = testStream(platform, login = login, viewers = viewers, displayName = login)

    private fun TopLiveViewModel.logins() = state.value.streams.map { it.channel.login }

    private fun TopLiveViewModel.viewers() = state.value.streams.map { it.viewers }

    private fun TestScope.look(vm: TopLiveViewModel): Job {
        val visit = backgroundScope.launch { vm.state.collect {} }
        runCurrent()
        return visit
    }

    private fun TestScope.wait(seconds: Int) {
        advanceTimeBy(seconds.seconds)
        runCurrent()
    }

    /** Twitch shows a, b and c, then answers with c first, a nearly empty, b gone and d new. */
    private fun answerWith(vararg streams: Stream) {
        twitch.topLive = { pageOf(*streams) }
    }

    private fun showThree() = answerWith(s("a", 300), s("b", 200), s("c", 100))

    private fun reorder() = answerWith(s("c", 900), s("a", 5), s("d", 1))

    @Test
    fun refreshesEveryMinuteWhileWatched() =
        runTest {
            look(viewModel())
            assertEquals(1 to 1, twitch.topLiveCalls to kick.topLiveCalls)

            wait(60)
            assertEquals(2 to 2, twitch.topLiveCalls to kick.topLiveCalls)

            wait(60)
            assertEquals(3 to 3, twitch.topLiveCalls to kick.topLiveCalls)
        }

    @Test
    fun stopsWhenNobodyLooks() =
        runTest {
            val vm = viewModel()
            look(vm).cancel()

            advanceTimeBy(10.minutes)
            assertEquals(1 to 1, twitch.topLiveCalls to kick.topLiveCalls)

            look(vm)
            assertEquals(2 to 2, twitch.topLiveCalls to kick.topLiveCalls)
        }

    @Test
    fun aMinuteThatEndsJustAfterTheLastLookAsksNothing() =
        runTest {
            val visit = look(viewModel())
            wait(58)

            visit.cancel()
            wait(4)

            assertEquals(1, twitch.topLiveCalls)
        }

    @Test
    fun clearingEndsTheRefreshing() =
        runTest {
            look(viewModel())

            harness.store.clear()
            advanceTimeBy(10.minutes)

            assertEquals(1, twitch.topLiveCalls)
        }

    @Test
    fun aFailedServiceIsAskedAgainByTheNextRefresh() =
        runTest {
            answerWith(s("t1", 900))
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            val vm = viewModel()
            look(vm)

            kick.topLive = { pageOf(s("k1", 950, Platform.KICK)) }
            wait(60)

            assertEquals(listOf("k1", "t1"), vm.logins())
            assertEquals(LivePage.Channels(null), vm.state.value.page)
        }

    @Test
    fun aServiceThatComesBackMovesNothingWhenPlacesAreKept() =
        runTest {
            answerWith(s("t1", 900))
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            val vm = viewModel(RefreshStyle.SAME_PLACES)
            look(vm)

            kick.topLive = { pageOf(s("k1", 950, Platform.KICK)) }
            wait(60)

            assertEquals(listOf("t1", "k1"), vm.logins())
        }

    /** Kick fails, and is back below Twitch at the first refresh. */
    private fun TestScope.kickComesBack(vm: TopLiveViewModel): Job {
        answerWith(s("t1", 900))
        kick.topLive = { Outcome.Failure(LurkError.Timeout) }
        val visit = look(vm)
        kick.topLive = { pageOf(s("k1", 950, Platform.KICK)) }
        wait(60)
        assertEquals(listOf("t1", "k1"), vm.logins())
        return visit
    }

    @Test
    fun aServiceThatCameBackTakesItsPlaceWhenTheListIsOpenedAgain() =
        runTest {
            val vm = viewModel(RefreshStyle.SAME_PLACES)
            val visit = kickComesBack(vm)
            wait(60)
            assertEquals(listOf("t1", "k1"), vm.logins(), "nothing moves while someone looks")

            visit.cancel()
            wait(60)
            look(vm)

            assertEquals(listOf("k1", "t1"), vm.logins())
        }

    @Test
    fun aServiceThatCameBackTakesItsPlaceWithoutBeingAskedAgain() =
        runTest {
            val vm = viewModel(RefreshStyle.SAME_PLACES)
            val visit = kickComesBack(vm)

            visit.cancel()
            wait(10)
            look(vm)

            assertEquals(listOf("k1", "t1"), vm.logins())
            assertEquals(2, kick.topLiveCalls)
        }

    @Test
    fun aRetriedServiceTakesItsPlaceAtTheNextRefresh() =
        runTest {
            answerWith(s("t1", 900))
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            val vm = viewModel()
            look(vm)
            kick.topLive = { pageOf(s("k1", 950, Platform.KICK)) }
            vm.onIntent(TopLiveIntent.Retry(Platform.KICK))
            runCurrent()
            assertEquals(listOf("t1", "k1"), vm.logins())

            wait(60)

            assertEquals(listOf("k1", "t1"), vm.logins())
        }

    @Test
    fun aRefreshLeavesARetryToFinish() =
        runTest {
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            val vm = viewModel()
            look(vm)
            val answer = CompletableDeferred<Unit>()
            kick.topLive = {
                answer.await()
                pageOf(s("k1", 500, Platform.KICK))
            }
            vm.onIntent(TopLiveIntent.Retry(Platform.KICK))
            runCurrent()

            wait(60)
            assertEquals(2, kick.topLiveCalls)

            answer.complete(Unit)
            runCurrent()
            assertEquals(listOf("k1"), vm.logins())
        }

    @Test
    fun loadsByItselfWhenTheNetworkReturns() =
        runTest {
            network.isOnline.value = false
            twitch.topLive = { Outcome.Failure(LurkError.Offline) }
            kick.topLive = { Outcome.Failure(LurkError.Offline) }
            val vm = viewModel()
            look(vm)
            assertEquals(LivePage.Offline, vm.state.value.page)

            answerWith(s("t1", 900))
            network.isOnline.value = true
            runCurrent()

            assertEquals(2, twitch.topLiveCalls)
            assertEquals(listOf("t1"), vm.logins())
        }

    @Test
    fun aRefreshWithoutANetworkIsMadeUpForWhenItReturns() =
        runTest {
            answerWith(s("t1", 900))
            val vm = viewModel()
            look(vm)
            network.isOnline.value = false
            twitch.topLive = { Outcome.Failure(LurkError.Offline) }
            kick.topLive = { Outcome.Failure(LurkError.Offline) }
            runCurrent()
            vm.onIntent(TopLiveIntent.Refresh)
            runCurrent()

            answerWith(s("t1", 900), s("t2", 800))
            kick.topLive = { pageOf(s("k1", 850, Platform.KICK)) }
            network.isOnline.value = true
            runCurrent()

            assertEquals(listOf("t1", "k1", "t2"), vm.logins())
            assertEquals(LivePage.Channels(notResponding = null), vm.state.value.page)
        }

    @Test
    fun asksNothingWhileThereIsNoNetwork() =
        runTest {
            look(viewModel())

            network.isOnline.value = false
            advanceTimeBy(10.minutes)

            assertEquals(1, twitch.topLiveCalls)
        }

    @Test
    fun newOrderKeepsLaterPages() =
        runTest {
            var first = listOf(s("t1", 900))
            twitch.topLive = { cursor ->
                if (cursor == null) {
                    pageOf(*first.toTypedArray(), next = "p2")
                } else {
                    pageOf(s("t3", 800), s("t5", 700), next = "p3")
                }
            }
            val vm = viewModel()
            look(vm)
            vm.onIntent(TopLiveIntent.LoadMore)
            runCurrent()

            first = listOf(s("t3", 901), s("t1", 890))
            wait(60)

            assertEquals(listOf("t3", "t1", "t5"), vm.logins())
            assertEquals(listOf(901L, 890L, 700L), vm.viewers())
        }

    /** Twitch shows t1, and its second page fails in a way that asking again would not help. */
    private fun TestScope.secondPageBreaks(vm: TopLiveViewModel): Job {
        twitch.topLive = { cursor ->
            if (cursor == null) pageOf(s("t1", 900), next = "old") else Outcome.Failure(LurkError.SchemaChanged)
        }
        val visit = look(vm)
        vm.onIntent(TopLiveIntent.LoadMore)
        runCurrent()
        assertEquals(mapOf(Platform.TWITCH to LurkError.SchemaChanged), vm.state.value.loadMoreErrors)
        assertEquals(false, vm.state.value.canLoadMore)
        twitch.topLive = { cursor ->
            when (cursor) {
                null -> pageOf(s("t1", 900), next = "new")
                "new" -> pageOf(s("t2", 800))
                else -> Outcome.Failure(LurkError.SchemaChanged)
            }
        }
        return visit
    }

    private fun TestScope.assertPagesOn(vm: TopLiveViewModel) {
        assertEquals(emptyMap(), vm.state.value.loadMoreErrors)
        vm.onIntent(TopLiveIntent.LoadMore)
        runCurrent()
        assertEquals(listOf("t1", "t2"), vm.logins())
    }

    @Test
    fun aRefreshLetsAListPageOnAfterAPageThatBroke() =
        runTest {
            val vm = viewModel()
            secondPageBreaks(vm)

            wait(60)

            assertPagesOn(vm)
        }

    @Test
    fun openingAgainLetsAListPageOnAfterAPageThatBroke() =
        runTest {
            val vm = viewModel(RefreshStyle.SAME_PLACES)
            val visit = secondPageBreaks(vm)
            wait(60)

            visit.cancel()
            wait(10)
            look(vm)

            assertPagesOn(vm)
        }

    @Test
    fun samePlacesOnlyUpdatesValues() =
        runTest {
            showThree()
            val vm = viewModel(RefreshStyle.SAME_PLACES)
            look(vm)

            reorder()
            wait(60)

            assertEquals(listOf("a", "b", "c"), vm.logins())
            assertEquals(listOf(5L, 200L, 900L), vm.viewers())
        }

    @Test
    fun samePlacesTakesTheNewOrderAfterReopening() =
        runTest {
            showThree()
            val vm = viewModel(RefreshStyle.SAME_PLACES)
            val visit = look(vm)
            visit.cancel()
            reorder()
            wait(60)

            look(vm)

            assertEquals(listOf("c", "a", "d"), vm.logins())
        }

    @Test
    fun openingAgainWithinTheMinuteTakesTheOrderHeldBack() =
        runTest {
            showThree()
            val vm = viewModel(RefreshStyle.SAME_PLACES)
            val visit = look(vm)
            reorder()
            wait(60)

            visit.cancel()
            wait(10)
            look(vm)

            assertEquals(listOf("c", "a", "d"), vm.logins())
            assertEquals(2, twitch.topLiveCalls)
        }

    @Test
    fun samePlacesTakesTheNewOrderWhenTheFilterChanges() =
        runTest {
            showThree()
            val vm = viewModel(RefreshStyle.SAME_PLACES)
            look(vm)
            reorder()
            wait(60)

            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.TWITCH))
            runCurrent()

            assertEquals(listOf("c", "a", "d"), vm.logins())
            assertEquals(2, twitch.topLiveCalls)
        }

    @Test
    fun comingBackShowsWhatWasThereBeforeAnythingElse() =
        runTest {
            answerWith(s("t1", 900))
            kick.topLive = { pageOf(s("k1", 500, Platform.KICK)) }
            val vm = viewModel()
            val visit = look(vm)
            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.KICK))
            runCurrent()
            visit.cancel()
            advanceTimeBy(10.minutes)
            assertEquals(listOf("k1"), vm.logins())

            val seen = mutableListOf<TopLiveUiState>()
            backgroundScope.launch { vm.state.collect { seen += it } }
            runCurrent()

            assertEquals(2, kick.topLiveCalls)
            assertEquals(listOf(listOf("k1")), seen.map { state -> state.streams.map { it.channel.login } }.distinct())
            assertEquals(listOf(PlatformFilter.KICK), seen.map { it.filter }.distinct())
            assertEquals(emptyList(), seen.filter { it.page == LivePage.Loading })
        }

    @Test
    fun whatArrivesAfterTheLastLookIsThereOnReturn() =
        runTest {
            val answer = CompletableDeferred<Unit>()
            twitch.topLive = {
                answer.await()
                pageOf(s("t1", 900))
            }
            val vm = viewModel()
            val visit = look(vm)
            visit.cancel()
            wait(10)

            answer.complete(Unit)
            runCurrent()

            assertEquals(listOf("t1"), vm.logins())
        }

    @Test
    fun filterIsRemembered() =
        runTest {
            val first = viewModel()
            look(first)
            first.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.KICK))
            runCurrent()

            val second = viewModel()
            val seen = mutableListOf<TopLiveUiState>()
            backgroundScope.launch { second.state.collect { seen += it } }
            runCurrent()

            assertEquals(PlatformFilter.KICK, second.state.value.filter)
            // Only values from before the settings were read may still say "all".
            val read = seen.dropWhile { it.filter == PlatformFilter.ALL }
            assertEquals(listOf(PlatformFilter.KICK), read.map { it.filter }.distinct())
        }

    @Test
    fun aRefreshNeverHidesWhatIsShown() =
        runTest {
            answerWith(s("t1", 900))
            kick.topLive = { pageOf(s("k1", 500, Platform.KICK)) }
            val vm = viewModel()
            look(vm)

            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            wait(60)

            assertEquals(listOf("t1", "k1"), vm.logins())
            assertEquals(LivePage.Channels(notResponding = Platform.KICK), vm.state.value.page)
        }
}
