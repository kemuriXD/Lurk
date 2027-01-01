package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.config.SevenTvIncident
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.emotes.EmoteLoaderRig.Companion.user
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class SevenTvOutageTest {
    private val second = EmoteChannel(Platform.TWITCH, "1000600")
    private val down = Answer(status = HttpStatusCode.ServiceUnavailable)

    private fun EmoteLoaderRig.breakDown(after: Duration = 0.seconds) {
        channelSet = {
            delay(after)
            down
        }
        global = channelSet
    }

    private fun EmoteLoaderRig.recover() {
        channelSet = { Answer(user("New")) }
        global = { Answer("""{"id":"global","emotes":[]}""") }
    }

    private fun EmoteLoaderRig.announce(incident: SevenTvIncident) =
        config.update {
            it.copy(emotes = it.emotes.copy(sevenTv = it.emotes.sevenTv.copy(incident = incident)))
        }

    @Test
    fun allChannelsShareOneSlowProbe() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.breakDown()
            rig.open()
            rig.open(rig.loader(EmoteRegistry()), second)
            rig.wait(10.minutes)
            assertTrue(rig.health.isDown)
            val asked = rig.sevenTv.size
            rig.wait(1.hours)
            val probes = rig.sevenTv.drop(asked)
            assertTrue(probes.size in 12..20, "${probes.size} probes")
            probes.zipWithNext { a, b -> b - a }.forEach { assertTrue(it in 3.minutes..5.minutes, "$it") }
            val state = assertIs<EmoteState.Failed>(rig.loader.states.value[EmoteSource.SEVENTV_CHANNEL])
            assertNull(state.nextRetryAt)
        }

    @Test
    fun oneAnswerEndsItForEverybody() =
        runTest {
            val rig = EmoteLoaderRig(this)
            val other = EmoteRegistry()
            rig.breakDown()
            rig.open()
            rig.open(rig.loader(other), second)
            rig.wait(10.minutes)
            rig.recover()
            rig.wait(5.minutes + 1.seconds)
            assertFalse(rig.health.isDown)
            assertEquals(listOf("New"), rig.names)
            assertEquals(
                "New",
                other.snapshot.value
                    .find("New")
                    ?.name,
            )
        }

    /** The next channel takes over when the one that would have asked is closed. */
    @Test
    fun theProbeOutlivesAChannel() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.breakDown()
            val first = rig.open()
            val other = EmoteRegistry()
            rig.open(rig.loader(other), second)
            rig.wait(10.minutes)
            first.cancel()
            rig.recover()
            rig.wait(10.minutes)
            assertEquals(
                "New",
                other.snapshot.value
                    .find("New")
                    ?.name,
            )
        }

    /** A probe waits as long as any request, or a slow service would count as gone. Nobody asks twice then. */
    @Test
    fun noSecondRequestsMeanwhile() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.announce(SevenTvIncident(active = true))
            rig.breakDown(after = 40.seconds)
            rig.open()
            rig.wait(39.seconds)
            assertEquals(2, rig.sevenTv.size)
            assertEquals(EmoteLoaderRig.DEFAULT_TIMEOUT_MS, rig.timeouts.last())
            rig.wait(5.minutes + 30.seconds)
            assertEquals(3, rig.sevenTv.size)
            assertEquals(60_000, rig.timeouts.last())
        }

    @Test
    fun anAnnouncedIncidentStartsItAndAnAnswerEndsIt() =
        runTest {
            val rig = EmoteLoaderRig(this)
            assertNull(rig.health.trouble.first())
            rig.announce(SevenTvIncident(active = true, message = "Back soon"))
            assertTrue(rig.health.isDown)
            assertEquals(SevenTvTrouble(announced = true, message = "Back soon"), rig.health.trouble.first())
            rig.open()
            assertFalse(rig.health.isDown)
            assertEquals(
                "Back soon",
                rig.health.trouble
                    .first()
                    ?.message,
                "it is said until it is taken back",
            )
            rig.announce(SevenTvIncident())
            assertNull(rig.health.trouble.first())
        }

    @Test
    fun aReloadAsksAtOnce() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.breakDown()
            rig.open()
            rig.wait(10.minutes)
            val asked = rig.sevenTv.size
            rig.loader.reload()
            rig.wait(0.seconds)
            assertEquals(asked + 2, rig.sevenTv.size)
        }

    @Test
    fun personalSetsAreNotAskedFor() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.announce(SevenTvIncident(active = true))
            assertFailsWith<LurkException> { rig.api.sevenTvSet("set2") }
            assertEquals(0, rig.sevenTv.size)
        }

    @Test
    fun onlyFailuresOfTheServiceInARowCount() {
        val health = SevenTvHealth()
        repeat(3) { health.failed(LurkError.Http(503)) }
        health.worked()
        repeat(3) { health.failed(LurkError.Timeout) }
        repeat(9) { health.failed(LurkError.Offline) }
        repeat(9) { health.failed(LurkError.SchemaChanged) }
        assertFalse(health.isDown)
        health.failed(LurkError.Http(500))
        assertTrue(health.isDown)
    }
}
