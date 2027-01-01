package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.emotes.EmoteLoaderRig.Companion.user
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class EmoteLoaderRefreshTest {
    @Test
    fun savedEmotesShowBeforeTheServiceAnswers() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.save("Old", age = 300.days)
            rig.channelSet = {
                delay(25.seconds)
                Answer(user("New"))
            }
            rig.open()
            assertEquals(listOf("Old"), rig.names)
            assertEquals(1, rig.asked.size)
            rig.wait(26.seconds)
            assertEquals(listOf("New"), rig.names)
        }

    @Test
    fun savedEmotesThatAreNewEnoughAreNotAskedForAgain() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.save("Old", age = 29.minutes)
            rig.open()
            assertEquals(listOf("Old"), rig.names)
            assertEquals(0, rig.asked.size)
        }

    @Test
    fun aFailedSourceIsTriedForAsLongAsTheChannelIsOpen() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.channelSet = { Answer(status = HttpStatusCode.BadRequest) }
            rig.open()
            rig.wait(1.hours)
            val slow = rig.asked.drop(1 + QUICK_RETRIES)
            assertTrue(slow.size in 9..30, "${slow.size} slow retries")
            slow.zipWithNext { a, b -> b - a }.forEach { assertTrue(it in 2.minutes..5.minutes, "$it") }

            rig.channelSet = { Answer(user("New")) }
            rig.wait(5.minutes)
            assertEquals(listOf("New"), rig.names)
            val asked = rig.asked.size
            rig.wait(1.hours)
            assertEquals(asked, rig.asked.size)
        }

    @Test
    fun aFailedSourceIsTriedAtOnceWhenTheNetworkIsBack() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.network.isOnline.value = false
            rig.open()
            rig.wait(1.hours)
            assertEquals(0, rig.asked.size)
            rig.network.isOnline.value = true
            rig.wait(0.seconds)
            assertEquals(listOf("New"), rig.names)
        }

    private companion object {
        const val QUICK_RETRIES = 5
    }
}
