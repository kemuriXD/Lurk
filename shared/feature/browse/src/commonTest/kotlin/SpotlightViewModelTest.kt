package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.CategorySort
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.testStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class SpotlightViewModelTest {
    private val harness = BrowseTestHarness()
    private val twitch = FakeStreamingPlatform(Platform.TWITCH)
    private val kick = FakeStreamingPlatform(Platform.KICK)
    private val network = FakeNetwork()

    /** Every category whose channels were asked for, as platform and ID. */
    private val asked = mutableListOf<String>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(harness.dispatcher)
        answerCategories(twitch)
        answerCategories(kick)
    }

    @AfterTest
    fun tearDown() {
        harness.store.clear()
        Dispatchers.resetMain()
    }

    private fun viewModel(): SpotlightViewModel =
        harness.create(SpotlightViewModel::class) {
            SpotlightViewModel(
                listOf(twitch, kick),
                TestDispatchers(harness.dispatcher),
                network,
                harness.dispatcher.scheduler.timeSource,
            )
        }

    private fun s(
        login: String,
        viewers: Long,
        platform: Platform = Platform.TWITCH,
    ): Stream = testStream(platform, login = login, viewers = viewers, displayName = login)

    private fun category(
        platform: Platform,
        id: String,
        name: String,
        viewers: Long,
    ) = Category(platform, id, name, boxArtUrl = null, viewers = viewers)

    /** One channel in every category of [platform], named after the category's ID. */
    private fun answerCategories(platform: FakeStreamingPlatform) {
        platform.liveInCategory = { id, _, sort ->
            assertEquals(CategorySort.VIEWERS_HIGH, sort)
            asked += "${platform.id} $id"
            pageOf(s("in$id", 10, platform.id))
        }
    }

    private fun live(
        platform: FakeStreamingPlatform,
        vararg streams: Stream,
    ) {
        platform.topLive = { pageOf(*streams) }
    }

    private fun categories(
        platform: FakeStreamingPlatform,
        vararg categories: Category,
    ) {
        platform.categories = { pageOf(*categories) }
    }

    private fun twitchCategories(count: Int) {
        categories(
            twitch,
            *Array(count) { category(Platform.TWITCH, "c${it + 1}", "Category ${it + 1}", 1_000L - it) },
        )
    }

    private fun TestScope.look(vm: SpotlightViewModel): Job {
        val visit = backgroundScope.launch { vm.state.collect {} }
        runCurrent()
        return visit
    }

    private fun TestScope.wait(seconds: Int) {
        advanceTimeBy(seconds.seconds)
        runCurrent()
    }

    private fun TestScope.focus(
        vm: SpotlightViewModel,
        row: String,
        stream: Stream? = null,
    ) {
        vm.onIntent(SpotlightIntent.Focus(row, stream?.let { "${it.channel.platform}:${it.channel.login}" }))
        runCurrent()
    }

    private val SpotlightViewModel.picked get() =
        state.value.picked
            ?.channel
            ?.login

    private fun SpotlightViewModel.logins(row: Int = 0) =
        state.value.rows[row]
            .streams
            .map { it.channel.login }

    private val SpotlightViewModel.categoryNames get() = state.value.rows.mapNotNull { it.category }

    @Test
    fun opensOnTheBiggestChannel() =
        runTest {
            live(twitch, s("t1", 500))
            live(kick, s("k1", 900, Platform.KICK))
            val vm = viewModel()

            look(vm)

            assertEquals("k1", vm.picked)
            assertEquals(
                "live",
                vm.state.value.rows
                    .first()
                    .id,
            )
            assertEquals(
                null,
                vm.state.value.rows
                    .first()
                    .category,
            )
            assertEquals(listOf("k1", "t1"), vm.logins())
            assertEquals(LivePage.Channels(null), vm.state.value.page)
        }

    @Test
    fun theFirstRowHoldsTwentyChannels() =
        runTest {
            live(twitch, *Array(25) { s("t$it", 1_000L - it) })
            val vm = viewModel()

            look(vm)

            assertEquals(20, vm.logins().size)
        }

    @Test
    fun movingChangesThePickAfterAPause() =
        runTest {
            val streams = arrayOf(s("a", 400), s("b", 300), s("c", 200), s("d", 100))
            live(twitch, *streams)
            val vm = viewModel()
            val picks = mutableListOf<String?>()
            backgroundScope.launch { vm.state.collect { picks += it.picked?.channel?.login } }
            runCurrent()

            streams.drop(1).forEachIndexed { index, stream ->
                if (index > 0) advanceTimeBy(100.milliseconds)
                focus(vm, "live", stream)
            }
            advanceTimeBy(299.milliseconds)
            runCurrent()
            assertEquals("a", vm.picked)

            advanceTimeBy(1.milliseconds)
            runCurrent()
            assertEquals(listOf(null, "a", "d"), picks.distinct())
        }

    @Test
    fun watchTakesTheCardPassedOnTheWayUpToIt() =
        runTest {
            live(twitch, s("a", 900), s("b", 100))
            twitchCategories(1)
            val vm = viewModel()
            look(vm)
            val category = vm.state.value.rows[1]
            focus(vm, category.id, category.streams.first())
            wait(1)
            assertEquals("inc1", vm.picked)

            focus(vm, "live", s("b", 100))
            advanceTimeBy(200.milliseconds)
            focus(vm, "live")

            assertEquals("b", vm.picked)
        }

    @Test
    fun watchStillTakesThatCardAfterARefreshInBetween() =
        runTest {
            live(twitch, s("a", 900), s("b", 100))
            val vm = viewModel()
            look(vm)

            focus(vm, "live", s("b", 100))
            vm.onIntent(SpotlightIntent.Refresh)
            runCurrent()
            focus(vm, "live")

            assertEquals("b", vm.picked)
        }

    @Test
    fun goingStraightDownFromWatchPicksFromTheRowAgain() =
        runTest {
            live(twitch, s("a", 900), s("b", 100))
            val vm = viewModel()
            look(vm)
            focus(vm, "live", s("b", 100))
            focus(vm, "live")

            focus(vm, "live", s("a", 900))
            assertEquals("b", vm.picked)
            wait(1)

            assertEquals("a", vm.picked)
        }

    @Test
    fun aRowStillLoadingDropsAPickThatWaitsInAnotherRow() =
        runTest {
            live(twitch, s("a", 900), s("b", 100))
            twitchCategories(1)
            val vm = viewModel()
            look(vm)

            focus(vm, "live", s("b", 100))
            focus(
                vm,
                vm.state.value.rows[1]
                    .id,
            )
            wait(1)
            // Nor does Watch bring it back.
            focus(vm, "live")

            assertEquals("a", vm.picked)
        }

    @Test
    fun watchKeepsItsChannelWhenNothingWaits() =
        runTest {
            live(twitch, s("a", 900), s("b", 100))
            val vm = viewModel()
            look(vm)
            focus(vm, "live", s("b", 100))
            wait(1)

            focus(vm, "live")
            wait(1)

            assertEquals("b", vm.picked)
        }

    @Test
    fun aRefreshKeepsThePick() =
        runTest {
            live(twitch, s("a", 900), s("b", 100))
            val vm = viewModel()
            look(vm)

            live(twitch, s("b", 1_000), s("a", 5))
            wait(60)

            assertEquals("a", vm.picked)
            assertEquals(
                5L,
                vm.state.value.picked
                    ?.viewers,
            )
            assertEquals(listOf("a", "b"), vm.logins())
        }

    @Test
    fun openingAgainTakesTheNewOrderAndKeepsThePick() =
        runTest {
            live(twitch, s("a", 900), s("b", 100))
            val vm = viewModel()
            val visit = look(vm)
            live(twitch, s("b", 1_000), s("a", 5))
            wait(60)

            visit.cancel()
            wait(10)
            look(vm)

            assertEquals(listOf("b", "a"), vm.logins())
            assertEquals("a", vm.picked)
        }

    @Test
    fun comingBackShowsWhatWasThereBeforeAnythingElse() =
        runTest {
            live(twitch, s("t1", 900))
            twitchCategories(1)
            val vm = viewModel()
            look(vm).cancel()
            advanceTimeBy(10.minutes)
            assertEquals("t1", vm.picked)

            val seen = mutableListOf<SpotlightUiState>()
            backgroundScope.launch { vm.state.collect { seen += it } }
            runCurrent()

            assertEquals(2, twitch.topLiveCalls)
            assertEquals(emptyList(), seen.filter { it.page == LivePage.Loading })
            assertEquals(
                listOf(listOf(listOf("t1"), listOf("inc1"))),
                seen.map { state -> state.rows.map { row -> row.streams.map { it.channel.login } } }.distinct(),
            )
        }

    @Test
    fun categoriesWithTheSameNameAreOneRow() =
        runTest {
            categories(twitch, category(Platform.TWITCH, "1", "Just Chatting", 300_000))
            categories(kick, category(Platform.KICK, "2", "just chatting ", 50_000))
            twitch.liveInCategory = { _, _, _ -> pageOf(s("t1", 100), s("t2", 900)) }
            kick.liveInCategory = { _, _, _ -> pageOf(s("k1", 500, Platform.KICK)) }
            live(twitch, s("t9", 2_000))
            val vm = viewModel()

            look(vm)

            assertEquals(listOf("Just Chatting"), vm.categoryNames)
            assertEquals(listOf("t2", "k1", "t1"), vm.logins(1))
        }

    @Test
    fun theFiveBiggestCategoriesFollow() =
        runTest {
            twitchCategories(6)
            // Together with Twitch's, the last one is the biggest of all.
            categories(
                kick,
                category(Platform.KICK, "k6", "Category 6", 5_000),
                category(Platform.KICK, "k7", "Category 7", 10),
            )
            val vm = viewModel()

            look(vm)

            assertEquals(
                listOf("Category 6", "Category 1", "Category 2", "Category 3", "Category 4"),
                vm.categoryNames,
            )
        }

    @Test
    fun aRowLoadsWhenItIsNext() =
        runTest {
            live(twitch, s("t1", 900))
            twitchCategories(3)
            val vm = viewModel()
            look(vm)
            assertEquals(1, twitch.topLiveCalls)
            assertEquals(listOf("TWITCH c1"), asked)
            assertEquals(
                listOf(false, false, true, true),
                vm.state.value.rows
                    .map { it.loading },
            )

            focus(
                vm,
                vm.state.value.rows[1]
                    .id,
            )

            assertEquals(listOf("TWITCH c1", "TWITCH c2"), asked)
        }

    @Test
    fun aCategoryWithNobodyLiveIsLeftOutAndTheOneAfterItLoads() =
        runTest {
            live(twitch, s("t1", 900))
            twitchCategories(3)
            twitch.liveInCategory = { id, _, _ -> if (id == "c1") pageOf() else pageOf(s("in$id", 10)) }
            val vm = viewModel()

            look(vm)

            assertEquals(listOf("Category 2", "Category 3"), vm.categoryNames)
            assertEquals(listOf("inc2"), vm.logins(1))
        }

    @Test
    fun oneServiceDownStillShows() =
        runTest {
            live(twitch, s("t1", 900))
            twitchCategories(1)
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            kick.categories = { Outcome.Failure(LurkError.Timeout) }
            val vm = viewModel()

            look(vm)

            assertEquals(LivePage.Channels(Platform.KICK), vm.state.value.page)
            assertEquals(listOf("t1"), vm.logins())
            assertEquals(listOf("inc1"), vm.logins(1))
        }

    @Test
    fun aServiceThatComesBackJoinsTheRowsWithoutMovingThem() =
        runTest {
            live(twitch, s("t1", 900))
            categories(twitch, category(Platform.TWITCH, "1", "Chess", 100))
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            kick.categories = { Outcome.Failure(LurkError.Timeout) }
            val vm = viewModel()
            look(vm)

            live(kick, s("k1", 5_000, Platform.KICK))
            categories(kick, category(Platform.KICK, "2", "chess", 900), category(Platform.KICK, "3", "Music", 800))
            wait(60)

            assertEquals(listOf("t1", "k1"), vm.logins())
            assertEquals(listOf("Chess", "Music"), vm.categoryNames)
            assertEquals(listOf("in1", "in2"), vm.logins(1))
            assertEquals("t1", vm.picked)
            assertEquals(LivePage.Channels(null), vm.state.value.page)
        }

    /** Twitch has a channel and a category, and Kick bigger ones, with [after] before each of Kick's answers. */
    private fun slowKick(after: Duration) {
        live(twitch, s("t1", 900))
        categories(twitch, category(Platform.TWITCH, "1", "Chess", 100))
        kick.topLive = {
            delay(after)
            pageOf(s("k1", 5_000, Platform.KICK))
        }
        kick.categories = {
            delay(after)
            pageOf(category(Platform.KICK, "2", "chess", 900), category(Platform.KICK, "3", "Music", 800))
        }
        kick.liveInCategory = { id, _, _ ->
            delay(after)
            pageOf(s("in$id", 5_000, Platform.KICK))
        }
    }

    @Test
    fun aServiceThatNeverAnswersHoldsThePageForAMomentOnly() =
        runTest {
            slowKick(after = Duration.INFINITE)
            val vm = viewModel()
            look(vm)

            advanceTimeBy(1_499.milliseconds)
            runCurrent()
            assertEquals(LivePage.Loading, vm.state.value.page)
            advanceTimeBy(1.milliseconds)
            runCurrent()

            assertEquals(LivePage.Channels(null), vm.state.value.page)
            assertEquals("t1", vm.picked)
            assertEquals(listOf("t1"), vm.logins())
            assertEquals(listOf("Chess"), vm.categoryNames)
            assertEquals(listOf("in1"), vm.logins(1))
        }

    @Test
    fun aLateServiceGoesToTheEndOfTheRows() =
        runTest {
            slowKick(after = 10.seconds)
            val vm = viewModel()
            look(vm)
            wait(2)
            focus(vm, "live", s("t1", 900))

            wait(20)

            assertEquals(listOf("t1", "k1"), vm.logins())
            assertEquals("t1", vm.picked)
            assertEquals(listOf("Chess", "Music"), vm.categoryNames)
            assertEquals(listOf("in1", "in2"), vm.logins(1))
        }

    @Test
    fun aLateServiceMovesNothingAfterARefreshEither() =
        runTest {
            slowKick(after = 100.milliseconds)
            val vm = viewModel()
            look(vm)
            wait(1)
            assertEquals(listOf("k1", "t1"), vm.logins())

            slowKick(after = 5.seconds)
            live(twitch, s("t1", 6_000), s("t2", 1))
            vm.onIntent(SpotlightIntent.Refresh)
            wait(2)
            assertEquals(listOf("t1", "k1", "t2"), vm.logins())
            wait(10)

            assertEquals(listOf("t1", "k1", "t2"), vm.logins())
        }

    @Test
    fun aServiceIsToBlameOnlyOnceItHasFailed() =
        runTest {
            slowKick(after = Duration.INFINITE)
            kick.topLive = {
                delay(30.seconds)
                Outcome.Failure(LurkError.Timeout)
            }
            val vm = viewModel()
            look(vm)
            wait(29)
            assertEquals(LivePage.Channels(null), vm.state.value.page)
            wait(1)
            assertEquals(LivePage.Channels(Platform.KICK), vm.state.value.page)

            // Asked again, and still no better answer than that.
            vm.onIntent(SpotlightIntent.Refresh)
            wait(10)
            assertEquals(LivePage.Channels(Platform.KICK), vm.state.value.page)
        }

    @Test
    fun aFailureDoesNotCutTheOtherServiceShort() =
        runTest {
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            twitch.topLive = {
                delay(5.seconds)
                pageOf(s("t1", 900))
            }
            val vm = viewModel()
            look(vm)
            wait(4)
            assertEquals(LivePage.Loading, vm.state.value.page)

            wait(1)

            assertEquals(listOf("t1"), vm.logins())
            assertEquals(LivePage.Channels(Platform.KICK), vm.state.value.page)
        }

    @Test
    fun aServiceWithNobodyLiveWaitsForTheOther() =
        runTest {
            slowKick(after = 5.seconds)
            live(twitch)
            val vm = viewModel()
            look(vm)
            wait(4)
            val first =
                vm.state.value.rows
                    .first()
            assertEquals("live" to true, first.id to first.loading)

            wait(1)

            assertEquals(listOf("k1"), vm.logins())
        }

    @Test
    fun stopsWhenNobodyLooks() =
        runTest {
            live(twitch, s("t1", 900))
            val vm = viewModel()
            look(vm).cancel()

            advanceTimeBy(10.minutes)
            assertEquals(1, twitch.topLiveCalls)

            look(vm)
            assertEquals(2, twitch.topLiveCalls)
        }

    @Test
    fun tryAgainAsksForEverything() =
        runTest {
            twitch.topLive = { Outcome.Failure(LurkError.Timeout) }
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            twitch.categories = { Outcome.Failure(LurkError.Timeout) }
            kick.categories = { Outcome.Failure(LurkError.Timeout) }
            val vm = viewModel()
            look(vm)
            assertEquals(LivePage.NotResponding(null), vm.state.value.page)

            live(twitch, s("t1", 900))
            twitchCategories(1)
            vm.onIntent(SpotlightIntent.Refresh)
            runCurrent()

            assertEquals("t1", vm.picked)
            assertEquals(listOf("Category 1"), vm.categoryNames)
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

            live(twitch, s("t1", 900))
            network.isOnline.value = true
            runCurrent()

            assertEquals("t1", vm.picked)
        }

    @Test
    fun aRefreshWithoutANetworkIsMadeUpForWhenItReturns() =
        runTest {
            network.isOnline.value = false
            twitch.topLive = { Outcome.Failure(LurkError.Offline) }
            kick.topLive = { Outcome.Failure(LurkError.Offline) }
            val vm = viewModel()
            look(vm)
            vm.onIntent(SpotlightIntent.Refresh)
            runCurrent()

            live(twitch, s("t1", 900))
            network.isOnline.value = true
            runCurrent()

            assertEquals("t1", vm.picked)
        }

    @Test
    fun nothingLiveAnywhereIsQuiet() =
        runTest {
            val vm = viewModel()

            look(vm)

            assertEquals(LivePage.Quiet(null, null), vm.state.value.page)
        }
}
