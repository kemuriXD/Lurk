package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.core.storage.PlatformFilterSetting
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

/** Refreshes over two services that answer at different times: neither ever stands above the other. */
@OptIn(ExperimentalCoroutinesApi::class)
class TopLiveRefreshOrderTest {
    private val harness = BrowseTestHarness()
    private val twitch = FakeStreamingPlatform(Platform.TWITCH)
    private val kick = FakeStreamingPlatform(Platform.KICK)
    private val network = FakeNetwork()
    private val settings = inMemorySettingsStore()

    /** Every list that was on screen, in order, each one once. */
    private val seen = mutableListOf<List<Long>>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(harness.dispatcher)
        twitch.answers(900, 700)
        kick.answers(800, 600)
    }

    @AfterTest
    fun tearDown() {
        harness.store.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.opened(style: RefreshStyle = RefreshStyle.NEW_ORDER): TopLiveViewModel {
        val vm =
            harness.create(TopLiveViewModel::class) {
                TopLiveViewModel(
                    listOf(twitch, kick),
                    TestDispatchers(harness.dispatcher),
                    network,
                    settings,
                    style,
                    harness.dispatcher.scheduler.timeSource,
                )
            }
        backgroundScope.launch {
            vm.state.collect { state ->
                val list = state.streams.map(Stream::viewers)
                if (list != seen.lastOrNull()) seen += list
            }
        }
        runCurrent()
        seen.retainAll(listOf(seen.last()))
        return vm
    }

    private fun FakeStreamingPlatform.page(
        vararg viewers: Long,
        next: String? = null,
    ): Outcome<Page<Stream>> =
        pageOf(*viewers.map { testStream(id, login = "$id$it", viewers = it) }.toTypedArray(), next = next)

    private fun FakeStreamingPlatform.answers(
        vararg viewers: Long,
        after: Long = 0,
        next: String? = null,
    ) {
        topLive = {
            delay(after)
            page(*viewers, next = next)
        }
    }

    private fun FakeStreamingPlatform.fails(after: Long = 0) {
        topLive = {
            delay(after)
            Outcome.Failure(LurkError.Timeout)
        }
    }

    private fun TestScope.wait(millis: Long) {
        advanceTimeBy(millis.milliseconds)
        runCurrent()
    }

    private fun TestScope.send(
        vm: TopLiveViewModel,
        intent: TopLiveIntent,
    ) {
        vm.onIntent(intent)
        runCurrent()
    }

    private fun TopLiveViewModel.viewers() = state.value.streams.map { it.viewers }

    @Test
    fun theFirstPagesAppearInOneStep() =
        runTest {
            twitch.answers(900, 700, after = 300)
            val vm = opened(RefreshStyle.SAME_PLACES)

            wait(299)
            assertEquals(LivePage.Loading, vm.state.value.page)
            wait(1)

            assertEquals(listOf(emptyList(), listOf(900L, 800L, 700L, 600L)), seen)
        }

    @Test
    fun aServiceThatIsTooLateAtOpeningHoldsNothingBackAndMovesNothing() =
        runTest {
            twitch.answers(900, 700, after = 3_000)
            val vm = opened(RefreshStyle.SAME_PLACES)

            wait(999)
            assertEquals(LivePage.Loading, vm.state.value.page)
            wait(1)
            assertEquals(listOf(800L, 600L), vm.viewers())
            wait(2_000)

            assertEquals(listOf(800L, 600L, 900L, 700L), vm.viewers())
        }

    @Test
    fun aLateServiceAtOpeningIsMixedInWhereTheOrderMayChange() =
        runTest {
            twitch.answers(900, 700, after = 3_000)
            val vm = opened()

            wait(3_000)

            assertEquals(listOf(900L, 800L, 700L, 600L), vm.viewers())
        }

    @Test
    fun aServiceThatFailsAtOpeningHoldsNothingBack() =
        runTest {
            twitch.fails()
            val vm = opened(RefreshStyle.SAME_PLACES)
            assertEquals(listOf(800L, 600L), vm.viewers())
        }

    @Test
    fun aServiceThatFailsWhileTheOtherWaitsAtOpeningEndsTheWait() =
        runTest {
            twitch.fails(after = 300)
            val vm = opened(RefreshStyle.SAME_PLACES)

            wait(300)

            assertEquals(listOf(800L, 600L), vm.viewers())
        }

    @Test
    fun aRememberedFilterDoesNotWaitForTheHiddenService() =
        runTest {
            settings.update { it.copy(browseFilter = PlatformFilterSetting.KICK) }
            twitch.answers(900, 700, after = 3_000)
            val vm = opened(RefreshStyle.SAME_PLACES)

            assertEquals(listOf(800L, 600L), vm.viewers())
            wait(3_000)
            send(vm, TopLiveIntent.SelectFilter(PlatformFilter.ALL))

            assertEquals(listOf(900L, 800L, 700L, 600L), vm.viewers())
        }

    @Test
    fun aRefreshGoesToTheNewOrderInOneStep() =
        runTest {
            val vm = opened()
            twitch.answers(910, 710)
            kick.answers(810, 610, after = 300)

            send(vm, TopLiveIntent.Refresh)
            wait(299)
            assertTrue(vm.state.value.refreshing)
            wait(1)

            assertEquals(listOf(listOf(900L, 800L, 700L, 600L), listOf(910L, 810L, 710L, 610L)), seen)
            assertFalse(vm.state.value.refreshing)
        }

    @Test
    fun theOrderOfTheAnswersMakesNoDifference() =
        runTest {
            val vm = opened()
            twitch.answers(910, 710, after = 300)
            kick.answers(810, 610)

            send(vm, TopLiveIntent.Refresh)
            wait(300)

            assertEquals(listOf(listOf(900L, 800L, 700L, 600L), listOf(910L, 810L, 710L, 610L)), seen)
        }

    @Test
    fun aSlowServiceStaysMixedInAndTakesItsPlaceLater() =
        runTest {
            val vm = opened()
            twitch.answers(910, 710, after = 200)
            kick.answers(810, 610, after = 3_000)

            send(vm, TopLiveIntent.Refresh)
            wait(1_199)
            assertEquals(listOf(900L, 800L, 700L, 600L), vm.viewers())
            wait(1)
            assertEquals(listOf(910L, 800L, 710L, 600L), vm.viewers())
            assertTrue(vm.state.value.refreshing)

            wait(1_800)
            assertEquals(listOf(910L, 810L, 710L, 610L), vm.viewers())
            assertFalse(vm.state.value.refreshing)
            assertEquals(3, seen.size)
        }

    @Test
    fun aFailedServiceStaysMixedInAndHoldsNothingBack() =
        runTest {
            val vm = opened()
            twitch.answers(910, 710)
            kick.fails(after = 300)

            send(vm, TopLiveIntent.Refresh)
            wait(300)

            assertEquals(listOf(listOf(900L, 800L, 700L, 600L), listOf(910L, 800L, 710L, 600L)), seen)
            assertFalse(vm.state.value.refreshing)
        }

    @Test
    fun aServiceAfterAFailedOneShowsWhenItArrives() =
        runTest {
            val vm = opened()
            twitch.answers(910, 710, after = 300)
            kick.fails()

            send(vm, TopLiveIntent.Refresh)
            wait(300)

            assertEquals(listOf(910L, 800L, 710L, 600L), vm.viewers())
            assertFalse(vm.state.value.refreshing)
        }

    @Test
    fun laterPagesOfASlowServiceStayBelowTheNewFirstPages() =
        runTest {
            twitch.answers(900, next = "2")
            kick.answers(800, next = "2")
            val vm = opened()
            twitch.answers(850)
            kick.answers(870)
            send(vm, TopLiveIntent.LoadMore)
            assertEquals(listOf(900L, 800L, 870L, 850L), vm.viewers())
            twitch.answers(790)
            kick.fails()

            send(vm, TopLiveIntent.Refresh)

            assertEquals(listOf(800L, 790L, 870L), vm.viewers())
        }

    @Test
    fun aFilterOnOneServiceWaitsForNobody() =
        runTest {
            val vm = opened()
            send(vm, TopLiveIntent.SelectFilter(PlatformFilter.TWITCH))
            twitch.answers(910)
            kick.answers(810, after = 300)

            send(vm, TopLiveIntent.Refresh)
            assertEquals(listOf(910L), vm.viewers())
            assertFalse(vm.state.value.refreshing)

            send(vm, TopLiveIntent.SelectFilter(PlatformFilter.ALL))
            assertEquals(listOf(910L, 800L, 600L), vm.viewers())
            wait(300)
            assertEquals(listOf(910L, 810L), vm.viewers())
        }

    @Test
    fun aFilterChangeShowsAHeldServiceAtOnce() =
        runTest {
            val vm = opened()
            twitch.answers(910, next = "2")
            kick.answers(810, after = 500)
            send(vm, TopLiveIntent.Refresh)
            assertEquals(listOf(900L, 800L, 700L, 600L), vm.viewers())

            send(vm, TopLiveIntent.SelectFilter(PlatformFilter.TWITCH))
            assertEquals(listOf(910L), vm.viewers())
            twitch.answers(950)
            send(vm, TopLiveIntent.LoadMore)
            assertEquals(listOf(910L, 950L), vm.viewers())

            send(vm, TopLiveIntent.SelectFilter(PlatformFilter.ALL))
            wait(500)
            assertEquals(listOf(910L, 810L, 950L), vm.viewers())
            assertFalse(vm.state.value.refreshing)
        }

    @Test
    fun loadMoreAndRetryWorkAfterARefreshThatHalfFailed() =
        runTest {
            val vm = opened()
            twitch.answers(910, next = "2")
            kick.fails(after = 300)
            send(vm, TopLiveIntent.Refresh)
            send(vm, TopLiveIntent.LoadMore)
            send(vm, TopLiveIntent.Retry(Platform.KICK))
            assertEquals(2 to 2, twitch.topLiveCalls to kick.topLiveCalls)
            wait(300)

            twitch.answers(950)
            send(vm, TopLiveIntent.LoadMore)
            assertEquals(listOf(910L, 800L, 600L, 950L), vm.viewers())
            kick.answers(810)
            send(vm, TopLiveIntent.Retry(Platform.KICK))

            assertEquals(listOf(910L, 950L, 810L), vm.viewers())
        }

    @Test
    fun aSecondRefreshReplacesTheFirst() =
        runTest {
            val vm = opened()
            twitch.answers(910)
            kick.answers(810, after = 500)
            send(vm, TopLiveIntent.Refresh)
            twitch.answers(920)
            kick.answers(820, after = 500)
            wait(400)

            send(vm, TopLiveIntent.Refresh)
            wait(499)
            assertTrue(vm.state.value.refreshing)
            wait(1)

            assertEquals(listOf(920L, 820L), vm.viewers())
            assertFalse(vm.state.value.refreshing)
        }

    @Test
    fun aRefreshBringsAServiceBackInAmongTheOther() =
        runTest {
            kick.fails()
            val vm = opened()
            kick.answers(800, 600, after = 300)

            send(vm, TopLiveIntent.Refresh)
            wait(300)

            assertEquals(listOf(listOf(900L, 700L), listOf(900L, 800L, 700L, 600L)), seen)
        }

    @Test
    fun theMinuteRefreshKeepsBothServicesMixed() =
        runTest {
            val vm = opened()
            twitch.answers(910, 710)
            kick.answers(810, 610, after = 300)

            wait(60_000)
            assertEquals(listOf(910L, 800L, 710L, 600L), vm.viewers())
            wait(300)
            assertEquals(listOf(910L, 810L, 710L, 610L), vm.viewers())
        }

    @Test
    fun theMinuteRefreshPutsAReturningServiceBelowAPageThatCameFirst() =
        runTest {
            twitch.answers(900, next = "2")
            kick.fails()
            val vm = opened(RefreshStyle.SAME_PLACES)
            twitch.answers(900, next = "2")
            kick.answers(800, after = 2_000)
            wait(60_000)
            twitch.answers(850)
            send(vm, TopLiveIntent.LoadMore)
            assertEquals(listOf(900L, 850L), vm.viewers())

            wait(2_000)

            assertEquals(listOf(900L, 850L, 800L), vm.viewers())
        }

    @Test
    fun aReturningNetworkMixesBothServicesWhenNothingWasShown() =
        runTest {
            network.isOnline.value = false
            twitch.fails()
            kick.fails()
            val vm = opened(RefreshStyle.SAME_PLACES)
            twitch.answers(900, 700)
            kick.answers(800, 600, after = 300)

            network.isOnline.value = true
            wait(300)

            assertEquals(listOf(900L, 800L, 700L, 600L), vm.viewers())
        }
}
