package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.emotes.EmoteLoaderRig.Companion.user
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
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
}
