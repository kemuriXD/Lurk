package io.github.kemurixd.lurk.feature.browse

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
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** Spotlight over two fake services, for the tests of [SpotlightViewModel]. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class SpotlightTestBase {
    internal val harness = BrowseTestHarness()
    protected val twitch = FakeStreamingPlatform(Platform.TWITCH)
    protected val kick = FakeStreamingPlatform(Platform.KICK)
    internal val network = FakeNetwork()

    /** Every category whose channels were asked for, as platform and ID. */
    protected val asked = mutableListOf<String>()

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

    protected fun viewModel(): SpotlightViewModel =
        harness.create(SpotlightViewModel::class) {
            SpotlightViewModel(
                listOf(twitch, kick),
                TestDispatchers(harness.dispatcher),
                network,
                harness.dispatcher.scheduler.timeSource,
            )
        }

    protected fun s(
        login: String,
        viewers: Long,
        platform: Platform = Platform.TWITCH,
    ): Stream = testStream(platform, login = login, viewers = viewers, displayName = login)

    protected fun category(
        platform: Platform,
        id: String,
        name: String,
        viewers: Long,
    ) = Category(platform, id, name, boxArtUrl = null, viewers = viewers)

    /** One channel in every category of [platform], named after the category's ID. */
    protected fun answerCategories(platform: FakeStreamingPlatform) {
        platform.liveInCategory = { id, _, sort ->
            assertEquals(CategorySort.VIEWERS_HIGH, sort)
            asked += "${platform.id} $id"
            pageOf(s("in$id", 10, platform.id))
        }
    }

    protected fun live(
        platform: FakeStreamingPlatform,
        vararg streams: Stream,
    ) {
        platform.topLive = { pageOf(*streams) }
    }

    protected fun categories(
        platform: FakeStreamingPlatform,
        vararg categories: Category,
    ) {
        platform.categories = { pageOf(*categories) }
    }

    protected fun twitchCategories(count: Int) {
        categories(
            twitch,
            *Array(count) { category(Platform.TWITCH, "c${it + 1}", "Category ${it + 1}", 1_000L - it) },
        )
    }

    protected fun TestScope.look(vm: SpotlightViewModel): Job {
        val visit = backgroundScope.launch { vm.state.collect {} }
        runCurrent()
        return visit
    }

    protected fun TestScope.wait(seconds: Int) {
        advanceTimeBy(seconds.seconds)
        runCurrent()
    }

    protected fun TestScope.focus(
        vm: SpotlightViewModel,
        row: String,
        stream: Stream? = null,
    ) {
        vm.onIntent(SpotlightIntent.Focus(row, stream?.let { "${it.channel.platform}:${it.channel.login}" }))
        runCurrent()
    }

    protected val SpotlightViewModel.picked get() =
        state.value.picked
            ?.channel
            ?.login

    protected fun SpotlightViewModel.logins(row: Int = 0) =
        state.value.rows[row]
            .streams
            .map { it.channel.login }

    protected val SpotlightViewModel.categoryNames get() = state.value.rows.mapNotNull { it.category }
}
