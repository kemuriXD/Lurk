package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.testStream
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class LiveNowTest {
    private val twitch = FakeStreamingPlatform(Platform.TWITCH)
    private val kick = FakeStreamingPlatform(Platform.KICK)

    private fun TestScope.source(): Flow<List<Stream>> =
        liveNow(listOf(twitch, kick), TestDispatchers(StandardTestDispatcher(testScheduler)))

    private fun TestScope.collect(source: Flow<List<Stream>> = source()): List<List<Stream>> {
        val seen = mutableListOf<List<Stream>>()
        backgroundScope.launch { source.collect { seen += it } }
        runCurrent()
        return seen
    }

    private fun FakeStreamingPlatform.shows(
        login: String,
        viewers: Long,
    ) {
        topLive = { pageOf(testStream(id, login, viewers)) }
    }

    private fun List<List<Stream>>.logins() = map { list -> list.map { it.channel.login } }

    @Test
    fun asksOnlyWhenItIsCollected() =
        runTest {
            val source = source()
            advanceTimeBy(5.minutes)
            assertEquals(0, twitch.topLiveCalls + kick.topLiveCalls)

            collect(source)

            assertEquals(1, twitch.topLiveCalls)
            assertEquals(1, kick.topLiveCalls)
        }

    @Test
    fun givesBothServicesTogetherByViewers() =
        runTest {
            twitch.topLive = { pageOf(testStream(Platform.TWITCH, "a", 10), testStream(Platform.TWITCH, "b", 5)) }
            kick.topLive = {
                delay(500.milliseconds)
                pageOf(testStream(Platform.KICK, "c", 7))
            }

            val seen = collect()
            advanceTimeBy(1.seconds)

            assertEquals(listOf(listOf("a", "c", "b")), seen.logins())
        }

    @Test
    fun asksAgainEachMinuteWhileCollected() =
        runTest {
            twitch.shows("a", 10)
            kick.shows("c", 7)
            val seen = mutableListOf<List<Stream>>()
            val collector = backgroundScope.launch { source().collect { seen += it } }
            advanceTimeBy(59.seconds)
            assertEquals(1, twitch.topLiveCalls)

            twitch.shows("b", 20)
            advanceTimeBy(2.seconds)
            assertEquals(2, twitch.topLiveCalls)
            assertEquals(2, kick.topLiveCalls)
            assertEquals(listOf(listOf("a", "c"), listOf("b", "c")), seen.logins())

            collector.cancel()
            advanceTimeBy(5.minutes)
            assertEquals(2, twitch.topLiveCalls)
            assertEquals(2, kick.topLiveCalls)
        }

    @Test
    fun aServiceThatFailsKeepsItsLastAnswer() =
        runTest {
            twitch.shows("a", 10)
            kick.shows("c", 7)
            val seen = collect()

            kick.topLive = { Outcome.Failure(LurkError.Timeout) }
            twitch.shows("b", 20)
            advanceTimeBy(61.seconds)
            assertEquals(listOf("b", "c"), seen.logins().last())

            kick.topLive = { error("a bug") }
            advanceTimeBy(60.seconds)
            kick.shows("d", 30)
            advanceTimeBy(60.seconds)
            assertEquals(listOf("d", "b"), seen.logins().last())
        }

    @Test
    fun oneAnswerIsEnough() =
        runTest {
            twitch.shows("a", 10)
            kick.topLive = { Outcome.Failure(LurkError.Blocked) }

            assertEquals(listOf(listOf("a")), collect().logins())
        }

    @Test
    fun aServiceThatDoesNotAnswerHoldsTheOtherUpOnlyBriefly() =
        runTest {
            twitch.shows("a", 10)
            kick.topLive = { awaitCancellation() }

            val seen = collect()
            assertTrue(seen.isEmpty())
            advanceTimeBy(2.seconds)
            runCurrent()
            assertEquals(listOf(listOf("a")), seen.logins())

            advanceTimeBy(60.seconds)
            assertEquals(2, twitch.topLiveCalls, "the other one is still asked again")
        }

    @Test
    fun saysNothingUntilOneHasAnswered() =
        runTest {
            twitch.topLive = { Outcome.Failure(LurkError.Offline) }
            kick.topLive = { Outcome.Failure(LurkError.Offline) }

            val seen = collect()
            advanceTimeBy(61.seconds)
            assertTrue(seen.isEmpty())

            kick.shows("c", 7)
            advanceTimeBy(60.seconds)
            assertEquals(listOf(listOf("c")), seen.logins())
        }

    @Test
    fun theModuleBindsIt() =
        runTest {
            twitch.shows("a", 10)
            val app =
                koinApplication {
                    modules(
                        browseModule,
                        module {
                            single<List<StreamingPlatform>> { listOf(twitch) }
                            single<DispatcherProvider> {
                                TestDispatchers(StandardTestDispatcher(testScheduler))
                            }
                        },
                    )
                }

            assertEquals(listOf(listOf("a")), collect(app.koin.get(LIVE_NOW)).logins())
            app.close()
        }
}
