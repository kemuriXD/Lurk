package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.inMemorySettingsStore
import io.github.kemurixd.lurk.feature.testing.testStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

/** Load-more over two services that answer at different times: a channel on screen never gets a new one above it. */
@OptIn(ExperimentalCoroutinesApi::class)
class TopLiveLoadMoreTest {
    private val harness = BrowseTestHarness()
    private val twitch = FakeStreamingPlatform(Platform.TWITCH)
    private val kick = FakeStreamingPlatform(Platform.KICK)

    /** Every list that was on screen, in order. */
    private val seen = mutableListOf<List<Long>>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(harness.dispatcher)
    }

    @AfterTest
    fun tearDown() {
        harness.store.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.opened(): TopLiveViewModel {
        val vm =
            harness.create(TopLiveViewModel::class) {
                TopLiveViewModel(
                    listOf(twitch, kick),
                    TestDispatchers(harness.dispatcher),
                    FakeNetwork(),
                    inMemorySettingsStore(),
                    RefreshStyle.SAME_PLACES,
                    harness.dispatcher.scheduler.timeSource,
                )
            }
        backgroundScope.launch { vm.state.collect { seen += it.streams.map(Stream::viewers) } }
        runCurrent()
        return vm
    }

    private fun FakeStreamingPlatform.page(
        vararg viewers: Long,
        next: String? = null,
    ) = pageOf(*viewers.map { testStream(id, login = "$id$it", viewers = it) }.toTypedArray(), next = next)

    /** A first page with [first] viewers at once, and a second with [second] after [after] milliseconds. */
    private fun FakeStreamingPlatform.pages(
        first: Long,
        vararg second: Long,
        after: Long = 0,
        next: String? = null,
    ) {
        topLive = { cursor ->
            if (cursor == null) {
                page(first, next = "2")
            } else {
                delay(after)
                page(*second, next = next)
            }
        }
    }

    private fun FakeStreamingPlatform.failsAfter(
        first: Long,
        after: Long,
    ) {
        topLive = { cursor ->
            if (cursor == null) {
                page(first, next = "2")
            } else {
                delay(after)
                Outcome.Failure(LurkError.Offline)
            }
        }
    }

    private fun TestScope.wait(millis: Long) {
        advanceTimeBy(millis.milliseconds)
        runCurrent()
    }

    private fun TestScope.loadMore(vm: TopLiveViewModel) {
        vm.onIntent(TopLiveIntent.LoadMore)
        runCurrent()
    }

    private fun TopLiveViewModel.viewers() = state.value.streams.map { it.viewers }

    private fun assertNothingMovedDown() {
        seen.zipWithNext { before, after -> assertEquals(before, after.take(before.size)) }
    }

    @Test
    fun theFirstHalfWaitsForTheOtherAndBothAreSortedTogether() =
        runTest {
            twitch.pages(900, 800, 600)
            kick.pages(500, 950, 700, after = 300)
            val vm = opened()

            loadMore(vm)
            wait(299)
            assertEquals(listOf(900L, 500L), vm.viewers())
            assertTrue(vm.state.value.loadingMore)

            wait(1)
            assertEquals(listOf(900L, 500L, 950L, 800L, 700L, 600L), vm.viewers())
            assertFalse(vm.state.value.loadingMore)
            assertNothingMovedDown()
        }

    @Test
    fun theOrderOfArrivalMakesNoDifference() =
        runTest {
            twitch.pages(900, 800, 600, after = 300)
            kick.pages(500, 950, 700)
            val vm = opened()

            loadMore(vm)
            wait(299)
            assertEquals(listOf(900L, 500L), vm.viewers())
            assertTrue(vm.state.value.loadingMore)

            wait(1)
            assertEquals(listOf(900L, 500L, 950L, 800L, 700L, 600L), vm.viewers())
            assertFalse(vm.state.value.loadingMore)
            assertNothingMovedDown()
        }

    @Test
    fun afterASecondTheFirstHalfShowsAndTheLateOneLandsBelowIt() =
        runTest {
            twitch.pages(900, 800, 600, after = 200)
            kick.pages(500, 700, 950, after = 3_000)
            val vm = opened()

            loadMore(vm)
            wait(1_199)
            assertEquals(listOf(900L, 500L), vm.viewers())

            wait(1)
            assertEquals(listOf(900L, 500L, 800L, 600L), vm.viewers())
            assertTrue(vm.state.value.loadingMore)

            wait(1_800)
            assertEquals(listOf(900L, 500L, 800L, 600L, 950L, 700L), vm.viewers())
            assertFalse(vm.state.value.loadingMore)
            assertNothingMovedDown()
        }

    @Test
    fun aFailedHalfLetsTheOtherOneShowAtOnce() =
        runTest {
            twitch.pages(900, 800)
            kick.failsAfter(500, after = 300)
            val vm = opened()

            loadMore(vm)
            assertEquals(listOf(900L, 500L), vm.viewers())

            wait(300)
            assertEquals(listOf(900L, 500L, 800L), vm.viewers())
            assertEquals(mapOf(Platform.KICK to LurkError.Offline), vm.state.value.loadMoreErrors)
            assertFalse(vm.state.value.loadingMore)
        }

    @Test
    fun aHalfAfterAFailedOneShowsWhenItArrives() =
        runTest {
            twitch.pages(900, 800, after = 300)
            kick.failsAfter(500, after = 0)
            val vm = opened()

            loadMore(vm)
            assertEquals(mapOf(Platform.KICK to LurkError.Offline), vm.state.value.loadMoreErrors)

            wait(300)
            assertEquals(listOf(900L, 500L, 800L), vm.viewers())
            assertFalse(vm.state.value.loadingMore)
        }

    @Test
    fun aServiceWithNothingMoreHoldsNothingBack() =
        runTest {
            twitch.pages(900, 800)
            kick.topLive = { kick.page(500) }
            val vm = opened()

            loadMore(vm)

            assertEquals(listOf(900L, 500L, 800L), vm.viewers())
            assertFalse(vm.state.value.loadingMore)
        }

    @Test
    fun aServiceTheFilterHidesHoldsNothingBack() =
        runTest {
            twitch.pages(900, 800)
            kick.pages(500, 950, after = 300)
            val vm = opened()
            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.TWITCH))

            loadMore(vm)

            assertEquals(listOf(900L, 800L), vm.viewers())
            assertEquals(1, kick.topLiveCalls)
        }

    @Test
    fun aServiceWaitingForItsRetryHoldsNothingBack() =
        runTest {
            twitch.pages(900, 800, next = "3")
            kick.failsAfter(500, after = 0)
            val vm = opened()
            loadMore(vm)
            twitch.topLive = { twitch.page(850) }

            loadMore(vm)

            assertEquals(listOf(900L, 500L, 800L, 850L), vm.viewers())
            assertEquals(2, kick.topLiveCalls)
            assertFalse(vm.state.value.loadingMore)
        }

    @Test
    fun nobodyAsksTwiceWhileAHalfIsHeldBack() =
        runTest {
            twitch.pages(900, 800, next = "3")
            kick.pages(500, 950, after = 300, next = "3")
            val vm = opened()
            loadMore(vm)

            wait(100)
            loadMore(vm)

            assertEquals(2, twitch.topLiveCalls)
            assertEquals(2, kick.topLiveCalls)
        }

    @Test
    fun aRetryThatOvertakesTheOtherHalfKeepsItsPlaceAboveIt() =
        runTest {
            twitch.pages(900, 800, after = 500)
            kick.failsAfter(500, after = 0)
            val vm = opened()
            loadMore(vm)
            kick.pages(500, 700, after = 300)

            vm.onIntent(TopLiveIntent.Retry(Platform.KICK))
            wait(300)
            assertEquals(listOf(900L, 500L, 700L), vm.viewers())

            wait(200)
            assertEquals(listOf(900L, 500L, 700L, 800L), vm.viewers())
            assertNothingMovedDown()
        }

    @Test
    fun aRetryThatTheOtherServiceOvertookLandsBelow() =
        runTest {
            twitch.pages(900, 800)
            kick.failsAfter(500, after = 0)
            val vm = opened()
            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.KICK))
            loadMore(vm)
            kick.pages(500, 950, after = 300)
            vm.onIntent(TopLiveIntent.Retry(Platform.KICK))
            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.TWITCH))
            loadMore(vm)
            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.ALL))
            runCurrent()
            assertEquals(listOf(900L, 500L, 800L), vm.viewers())

            wait(300)

            assertEquals(listOf(900L, 500L, 800L, 950L), vm.viewers())
        }

    @Test
    fun aPageAskedForUnderAnotherFilterLandsBelowWhatCameFirst() =
        runTest {
            twitch.pages(900, 800)
            kick.pages(500, 950, after = 300)
            val vm = opened()
            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.KICK))
            loadMore(vm)
            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.TWITCH))
            loadMore(vm)
            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.ALL))

            wait(300)

            assertEquals(listOf(900L, 500L, 800L, 950L), vm.viewers())
        }

    @Test
    fun aFilterChangeShowsAHeldHalfAtOnce() =
        runTest {
            twitch.pages(900, 800)
            kick.pages(500, 950, after = 300)
            val vm = opened()
            loadMore(vm)

            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.TWITCH))
            runCurrent()
            assertEquals(listOf(900L, 800L), vm.viewers())
            assertFalse(vm.state.value.loadingMore)

            vm.onIntent(TopLiveIntent.SelectFilter(PlatformFilter.ALL))
            wait(300)
            assertEquals(listOf(900L, 500L, 800L, 950L), vm.viewers())
        }

    @Test
    fun aRefreshWhileAHalfIsHeldBackStartsOver() =
        runTest {
            twitch.pages(900, 800)
            kick.pages(500, 950, after = 300)
            val vm = opened()
            loadMore(vm)

            vm.onIntent(TopLiveIntent.Refresh)
            wait(300)
            assertEquals(listOf(900L, 500L), vm.viewers())
            assertFalse(vm.state.value.loadingMore)

            loadMore(vm)
            wait(300)
            assertEquals(listOf(900L, 500L, 950L, 800L), vm.viewers())
        }

    @Test
    fun theNextLoadMoreWaitsForBothHalvesAgain() =
        runTest {
            twitch.pages(900, 800, next = "3")
            kick.pages(500, 950, after = 3_000, next = "3")
            val vm = opened()
            loadMore(vm)
            wait(3_000)
            twitch.topLive = { twitch.page(600) }
            kick.topLive = {
                delay(300)
                kick.page(700)
            }

            loadMore(vm)
            wait(299)
            assertEquals(listOf(900L, 500L, 800L, 950L), vm.viewers())

            wait(1)
            assertEquals(listOf(900L, 500L, 800L, 950L, 700L, 600L), vm.viewers())
            assertNothingMovedDown()
        }
}
