package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.model.Emote
import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.emotes.EmoteLoaderRig.Companion.user
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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

    @Test
    fun aRefreshKeepsTheOldEmotesUntilTheNewOnesCome() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.save("Old", age = 1.minutes)
            rig.open()
            assertEquals(0, rig.asked.size)
            rig.channelSet = {
                delay(5.seconds)
                Answer(user("New"))
            }
            rig.loader.refreshSevenTv()
            rig.wait(4.seconds)
            assertEquals(1, rig.asked.size)
            assertEquals(listOf("Old"), rig.names)
            rig.wait(1.seconds)
            assertEquals(listOf("New"), rig.names)
        }

    /** What is on its way may be from before the change. */
    @Test
    fun aRefreshDuringARequestAsksAgain() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.channelSet = {
                delay(5.seconds)
                Answer(user("New"))
            }
            rig.open()
            rig.loader.refreshSevenTv()
            rig.wait(20.seconds)
            assertEquals(2, rig.asked.size)
        }

    /** The app was away for a moment. What changed live since the fetch is not in the cache. */
    @Test
    fun loadingAgainDoesNotBringBackWhatWasSaved() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.open()
            rig.registry.removeEmote(EmoteProvider.SEVENTV, EmoteScope.CHANNEL, "New")
            rig.open()
            assertEquals(emptyList(), rig.names)
            assertEquals(1, rig.asked.size)
        }

    @Test
    fun whatChangesLiveDuringARefreshIsKept() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.channelSet = { Answer(user("Stays", "Goes")) }
            rig.open()
            rig.channelSet = {
                delay(5.seconds)
                Answer(user("Stays", "Goes", "Late"))
            }
            rig.loader.refreshSevenTv()
            rig.wait(4.seconds)
            rig.registry.addEmote(EmoteProvider.SEVENTV, EmoteScope.CHANNEL, emote("Came"))
            rig.registry.removeEmote(EmoteProvider.SEVENTV, EmoteScope.CHANNEL, "Goes")
            rig.registry.removeEmote(EmoteProvider.SEVENTV, EmoteScope.CHANNEL, "Late")
            rig.wait(2.seconds)
            assertEquals(listOf("Stays", "Came"), rig.names)

            rig.channelSet = { Answer(user("Stays", "Goes")) }
            rig.loader.refreshSevenTv()
            rig.wait(1.seconds)
            assertEquals(listOf("Stays", "Goes"), rig.names, "a later answer knows about it")
        }

    @Test
    fun liveChangesOfAnotherSetAreNotCarriedOver() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.open()
            rig.channelSet = {
                delay(5.seconds)
                Answer(user("Other").replace("set1", "set2"))
            }
            rig.loader.refreshSevenTv()
            rig.wait(4.seconds)
            rig.registry.addEmote(EmoteProvider.SEVENTV, EmoteScope.CHANNEL, emote("Came"))
            rig.wait(2.seconds)
            assertEquals(listOf("Other"), rig.names)
        }

    private fun emote(name: String) =
        Emote(name, name, EmoteProvider.SEVENTV, EmoteScope.CHANNEL, listOf(EmoteImage(1, "https://e.example/$name")))

    @Test
    fun aKickChannelIsAskedForByTheNumberOfThePerson() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.open(channel = EmoteChannel(Platform.KICK, "streamer", userId = "3000001"))
            assertEquals(listOf("https://7tv.io/v3/users/kick/3000001"), rig.users)
            assertEquals(listOf("New"), rig.names)
            assertNotNull(rig.cache.get("emotes:v1:SEVENTV_CHANNEL:kick:3000001"))
            assertNotNull(rig.cache.get("emotes:v1:SEVENTV_CHANNEL_SET:kick:3000001"))
        }

    @Test
    fun withoutThatNumberThereIsNothingToAskFor() =
        runTest {
            val rig = EmoteLoaderRig(this)
            rig.open(channel = EmoteChannel(Platform.KICK, "streamer"))
            assertEquals(0, rig.asked.size)
            assertEquals(setOf(EmoteSource.SEVENTV_GLOBAL), rig.loader.states.value.keys)
        }

    private companion object {
        const val QUICK_RETRIES = 5
    }
}
