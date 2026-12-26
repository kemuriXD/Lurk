package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.testChannel
import io.github.kemurixd.lurk.feature.testing.testStream
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformLiveCheckTest {
    private val twitch = FakeStreamingPlatform(Platform.TWITCH)
    private val kick = FakeStreamingPlatform(Platform.KICK)
    private val check = PlatformLiveCheck(listOf(twitch, kick))

    @Test
    fun asksTheChannelsOwnService() =
        runTest {
            kick.channel = { Outcome.Success(testChannel(Platform.KICK, live = testStream(Platform.KICK))) }

            assertEquals(Outcome.Success(true), check.isLive(KICK))
            assertEquals(Outcome.Success(false), check.isLive(TWITCH))
            assertEquals(1, kick.channelCalls)
            assertEquals(1, twitch.channelCalls)
        }

    @Test
    fun aFailureIsNoAnswer() =
        runTest {
            twitch.channel = { Outcome.Failure(LurkError.Timeout) }
            assertEquals(Outcome.Failure(LurkError.Timeout), check.isLive(TWITCH))

            twitch.channel = { throw LurkException(LurkError.Blocked) }
            assertEquals(Outcome.Failure(LurkError.Blocked), check.isLive(TWITCH))

            twitch.channel = { error("a bug") }
            assertEquals(Outcome.Failure(LurkError.Unexpected), check.isLive(TWITCH))
        }

    @Test
    fun aServiceTheAppDoesNotHaveIsNoAnswer() =
        runTest {
            assertEquals(Outcome.Failure(LurkError.Unsupported), PlatformLiveCheck(listOf(twitch)).isLive(KICK))
        }

    private companion object {
        val TWITCH = ChannelRef(Platform.TWITCH, "streamer1")
        val KICK = ChannelRef(Platform.KICK, "streamer1")
    }
}
