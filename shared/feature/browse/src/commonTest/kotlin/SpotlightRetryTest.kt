package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** [SpotlightIntent.Retry]: one service is asked again, and only it. */
@OptIn(ExperimentalCoroutinesApi::class)
class SpotlightRetryTest : SpotlightTestBase() {
    /** Twitch answers with a channel and a category, and Kick not at all. */
    private fun kickDown() {
        live(twitch, s("t1", 900))
        categories(twitch, category(Platform.TWITCH, "1", "Chess", 100))
        kick.topLive = { Outcome.Failure(LurkError.Timeout) }
        kick.categories = { Outcome.Failure(LurkError.Timeout) }
    }

    private fun kickBack() {
        live(kick, s("k1", 5_000, Platform.KICK))
        categories(kick, category(Platform.KICK, "2", "chess", 900), category(Platform.KICK, "3", "Music", 800))
    }

    private fun TestScope.askAgain(
        vm: SpotlightViewModel,
        platform: Platform = Platform.KICK,
    ) {
        vm.onIntent(SpotlightIntent.Retry(platform))
        runCurrent()
    }

    private val FakeStreamingPlatform.calls get() = Triple(topLiveCalls, categoriesCalls, liveInCategoryCalls)

    @Test
    fun tryAgainAsksOnlyTheServiceThatFailed() =
        runTest {
            kickDown()
            val vm = viewModel()
            look(vm)
            val before = twitch.calls

            askAgain(vm)

            assertEquals(Triple(2, 2, 0), kick.calls)
            assertEquals(before, twitch.calls)

            // Nothing of Twitch's failed, so there is nothing to ask it for.
            askAgain(vm, Platform.TWITCH)
            assertEquals(before, twitch.calls)
        }

    @Test
    fun aServiceAskedAgainJoinsAtTheEnd() =
        runTest {
            kickDown()
            val vm = viewModel()
            look(vm)

            kickBack()
            askAgain(vm)

            assertEquals(listOf("t1", "k1"), vm.logins())
            assertEquals("t1", vm.picked)
            assertEquals(listOf("Chess", "Music"), vm.categoryNames)
            assertEquals(listOf("in1", "in2"), vm.logins(1))
            assertEquals(LivePage.Channels(null), vm.state.value.page)
            // The row that learnt of Kick's category asked Kick only.
            assertEquals(1, twitch.liveInCategoryCalls)
        }

    @Test
    fun askingAgainWhileItIsAskingDoesNothing() =
        runTest {
            kickDown()
            val vm = viewModel()
            look(vm)
            kick.topLive = {
                delay(10.seconds)
                pageOf(s("k1", 5_000, Platform.KICK))
            }

            askAgain(vm)
            askAgain(vm)

            assertEquals(2, kick.topLiveCalls)
            assertEquals(LivePage.Channels(Platform.KICK), vm.state.value.page)
            wait(10)
            assertEquals(listOf("t1", "k1"), vm.logins())
        }

    @Test
    fun failingAgainKeepsTheMessage() =
        runTest {
            kickDown()
            val vm = viewModel()
            look(vm)
            val before = vm.state.value

            askAgain(vm)

            assertEquals(2, kick.topLiveCalls)
            assertEquals(LivePage.Channels(Platform.KICK), vm.state.value.page)
            assertEquals(before, vm.state.value)
        }

    @Test
    fun askingAgainAsksTheCategoryRowsWhereItFailed() =
        runTest {
            live(twitch, s("t1", 900))
            categories(twitch, category(Platform.TWITCH, "1", "Chess", 100))
            categories(kick, category(Platform.KICK, "2", "chess", 900))
            kick.liveInCategory = { _, _, _ -> Outcome.Failure(LurkError.Timeout) }
            val vm = viewModel()
            look(vm)
            assertEquals(listOf("in1"), vm.logins(1))
            val before = twitch.calls

            answerCategories(kick)
            askAgain(vm)

            assertEquals(listOf("in1", "in2"), vm.logins(1))
            // Kick answered for the first row and its list, so only the category row is asked for.
            assertEquals(Triple(1, 1, 2), kick.calls)
            assertEquals(before, twitch.calls)
        }

    @Test
    fun askingOneServiceAgainKeepsWhatIsKnownOfTheOther() =
        runTest {
            twitch.topLive = { Outcome.Failure(LurkError.Timeout) }
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            val vm = viewModel()
            look(vm)

            askAgain(vm)
            assertEquals(LivePage.NotResponding(null), vm.state.value.page)

            live(kick, s("k1", 5_000, Platform.KICK))
            askAgain(vm)
            assertEquals(LivePage.Channels(Platform.TWITCH), vm.state.value.page)
        }

    @Test
    fun bothServicesCanBeAskedAgainAtOnce() =
        runTest {
            twitch.topLive = { Outcome.Failure(LurkError.Timeout) }
            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            val vm = viewModel()
            look(vm)
            kick.topLive = {
                delay(10.seconds)
                pageOf(s("k1", 5_000, Platform.KICK))
            }
            live(twitch, s("t1", 900))

            askAgain(vm)
            askAgain(vm, Platform.TWITCH)
            wait(10)

            assertEquals(listOf("t1", "k1"), vm.logins())
            assertEquals(LivePage.Channels(null), vm.state.value.page)
        }

    /** Kick is down, has been asked again, and takes longer to answer than the page takes to be due. */
    private fun TestScope.slowRetry(vm: SpotlightViewModel) {
        look(vm)
        kick.topLive = {
            delay(90.seconds)
            pageOf(s("k1", 5_000, Platform.KICK))
        }
        askAgain(vm)
    }

    @Test
    fun theMinuteRefreshDuringARetryAsksEveryone() =
        runTest {
            kickDown()
            val vm = viewModel()
            slowRetry(vm)
            live(twitch, s("t1", 950))
            kick.topLive = { pageOf(s("k1", 5_000, Platform.KICK)) }

            wait(60)

            assertEquals(2, twitch.topLiveCalls)
            assertEquals(3, kick.topLiveCalls)
            assertEquals(listOf("t1", "k1"), vm.logins())
            // The dropped answer of the retry does not come back.
            wait(40)
            assertEquals(listOf("t1", "k1"), vm.logins())
            assertEquals(LivePage.Channels(null), vm.state.value.page)
        }

    @Test
    fun aRefreshDuringARetryAsksEveryone() =
        runTest {
            kickDown()
            val vm = viewModel()
            slowRetry(vm)
            kickBack()

            vm.onIntent(SpotlightIntent.Refresh)
            runCurrent()

            assertEquals(3, kick.topLiveCalls)
            assertEquals(2, twitch.topLiveCalls)
            assertEquals(listOf("k1", "t1"), vm.logins())
        }

    @Test
    fun askingAgainDuringARefreshDoesNothing() =
        runTest {
            kickDown()
            val vm = viewModel()
            look(vm)
            kickBack()
            kick.topLive = {
                delay(10.seconds)
                pageOf(s("k1", 5_000, Platform.KICK))
            }
            vm.onIntent(SpotlightIntent.Refresh)
            runCurrent()

            askAgain(vm)

            assertEquals(2, kick.topLiveCalls)
            wait(10)
            assertEquals(listOf("t1", "k1"), vm.logins())
        }

    @Test
    fun aRowBeingRefreshedWithoutTheServiceIsAskedAgainWithIt() =
        runTest {
            kickDown()
            val vm = viewModel()
            look(vm)
            twitch.liveInCategory = { _, _, _ ->
                delay(10.seconds)
                pageOf(s("in1", 10))
            }
            // The minute refresh asks for the row with Twitch's ID alone.
            wait(60)

            kickBack()
            askAgain(vm)
            wait(10)

            assertEquals(listOf("in1", "in2"), vm.logins(1))
        }
}
