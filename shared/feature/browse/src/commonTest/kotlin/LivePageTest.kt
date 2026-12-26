package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.inMemorySettingsStore
import io.github.kemurixd.lurk.feature.testing.testStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class LivePageTest {
    private val harness = BrowseTestHarness()
    private val twitch = FakeStreamingPlatform(Platform.TWITCH)
    private val kick = FakeStreamingPlatform(Platform.KICK)
    private val network = FakeNetwork()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(harness.dispatcher)
    }

    @AfterTest
    fun tearDown() {
        harness.store.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.page(filter: PlatformFilter = PlatformFilter.ALL): LivePage {
        val vm =
            harness.create(TopLiveViewModel::class) {
                TopLiveViewModel(
                    listOf(twitch, kick),
                    TestDispatchers(harness.dispatcher),
                    network,
                    inMemorySettingsStore(),
                    RefreshStyle.NEW_ORDER,
                    harness.dispatcher.scheduler.timeSource,
                )
            }
        watch(vm.state)
        vm.onIntent(TopLiveIntent.SelectFilter(filter))
        runCurrent()
        return vm.state.value.page
    }

    private fun twitchHasAStream() {
        twitch.topLive = { pageOf(testStream(Platform.TWITCH)) }
    }

    @Test
    fun nothingLoadedIsLoading() =
        runTest {
            val never = CompletableDeferred<Unit>()
            twitch.topLive = {
                never.await()
                pageOf()
            }

            assertEquals(LivePage.Loading, page())
        }

    @Test
    fun noNetworkAndNoRowsIsOffline() =
        runTest {
            network.isOnline.value = false
            twitch.topLive = { Outcome.Failure(LurkError.Offline) }
            kick.topLive = { Outcome.Failure(LurkError.Offline) }

            assertEquals(LivePage.Offline, page())
        }

    @Test
    fun oneServiceFailingBesideRowsIsChannelsNamingIt() =
        runTest {
            twitchHasAStream()
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }

            assertEquals(LivePage.Channels(Platform.KICK), page())
        }

    @Test
    fun nothingLiveOnTheChosenServiceIsQuietAndOffersTheOther() =
        runTest {
            twitchHasAStream()

            assertEquals(LivePage.Quiet(Platform.KICK, Platform.TWITCH), page(PlatformFilter.KICK))
        }

    @Test
    fun nothingLiveAnywhereIsQuiet() =
        runTest {
            assertEquals(LivePage.Quiet(null, null), page())
        }

    @Test
    fun theChosenServiceFailingIsNotResponding() =
        runTest {
            twitchHasAStream()
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }

            assertEquals(LivePage.NotResponding(Platform.KICK), page(PlatformFilter.KICK))
        }

    @Test
    fun bothServicesFailingWhileOnlineIsNotResponding() =
        runTest {
            twitch.topLive = { Outcome.Failure(LurkError.Timeout) }
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }

            assertEquals(LivePage.NotResponding(null), page())
        }
}
