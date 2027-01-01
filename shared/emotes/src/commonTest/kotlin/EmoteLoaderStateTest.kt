package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.emotes.EmoteLoaderRig.Companion.START
import io.github.kemurixd.lurk.emotes.EmoteLoaderRig.Companion.user
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class EmoteLoaderStateTest {
    private val EmoteLoaderRig.state get() = loader.states.value[EmoteSource.SEVENTV_CHANNEL]

    private fun EmoteLoaderRig.answerSlowly(answer: Answer) {
        channelSet = {
            delay(5.seconds)
            answer
        }
    }

    @Test
    fun aSourceIsLoadingThenLoaded() =
        runTest {
            val rig = EmoteLoaderRig(this)
            assertEquals(emptyMap(), rig.loader.states.value)
            rig.answerSlowly(Answer(user("One", "Two")))
            rig.open()
            assertEquals(EmoteState.Loading(shown = 0), rig.state)
            rig.wait(5.seconds)
            assertEquals(EmoteState.Loaded(2, fromCache = false, fetchedAt = START + 5.seconds), rig.state)
            assertEquals(
                setOf(EmoteSource.SEVENTV_GLOBAL, EmoteSource.SEVENTV_CHANNEL),
                rig.loader.states.value.keys,
            )
        }

    @Test
    fun savedEmotesSayHowOldTheyAre() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.save("Old", age = 10.minutes)
            rig.open()
            assertEquals(EmoteState.Loaded(1, fromCache = true, fetchedAt = START - 10.minutes), rig.state)
        }

    @Test
    fun aChannelWithoutAnyHasNone() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.channelSet = { Answer(status = HttpStatusCode.NotFound) }
            rig.open()
            assertEquals(EmoteState.None, rig.state)
        }

    @Test
    fun aFailureSaysWhatShowsAndWhenItIsTriedAgain() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.save("Old", age = 2.hours)
            rig.channelSet = { Answer(status = HttpStatusCode.BadGateway) }
            rig.open()
            val failed = assertIs<EmoteState.Failed>(rig.state)
            assertEquals(LurkError.Http(502), failed.error)
            assertEquals(1, failed.shown)
            val next = assertNotNull(failed.nextRetryAt) - START
            val asked = rig.asked.size
            rig.wait(next - 1.milliseconds)
            assertEquals(asked, rig.asked.size)
            rig.wait(1.milliseconds)
            assertEquals(asked + 1, rig.asked.size)
        }

    @Test
    fun aReloadAsksForEverythingAndKeepsTheOldOnes() =
        runTest {
            val rig = EmoteLoaderRig(this, setOf(EmoteProvider.SEVENTV, EmoteProvider.BTTV, EmoteProvider.FFZ))
            rig.save("Old", age = 1.minutes)
            rig.open()
            rig.answerSlowly(Answer(user("New")))
            val others = rig.others.size
            rig.loader.reload()
            rig.wait(1.seconds)
            assertEquals(EmoteState.Loading(shown = 1), rig.state)
            assertEquals(listOf("Old"), rig.names)
            assertEquals(others + 5, rig.others.size)
            rig.wait(4.seconds)
            assertEquals(listOf("New"), rig.names)
            assertIs<EmoteState.Loaded>(rig.state)
        }

    /** The user doesn't have to wait for the slow retries. */
    @Test
    fun aReloadDoesNotWaitForTheNextRetry() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.channelSet = { Answer(status = HttpStatusCode.BadGateway) }
            rig.open()
            rig.wait(30.minutes)
            val asked = rig.asked.size
            rig.loader.reload()
            rig.wait(0.seconds)
            assertEquals(asked + 1, rig.asked.size)
            assertTrue(rig.state is EmoteState.Failed)
        }
}
