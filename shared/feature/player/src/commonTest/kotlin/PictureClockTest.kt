package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.playback.NewestPiece
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PictureClockTest {
    private val date = Instant.parse("2026-11-15T11:59:50Z")

    private val PlayerRig.shown: Pair<Instant?, PictureMotion>?
        get() =
            nowPlaying.pictureClock.picture.value
                ?.let { it.date to it.motion }

    private fun PlayerRig.shows(at: Instant) {
        engine.showPlayhead(at)
        wait(0.seconds)
    }

    @Test
    fun followsThePlayer() =
        runTest {
            val rig = PlayerRig(this)
            assertNull(rig.shown)
            rig.open()
            assertEquals(null to PictureMotion.LOADING, rig.shown)
            rig.emit(EngineState.Playing)
            rig.shows(date)
            assertEquals(date to PictureMotion.MOVING, rig.shown)
            assertEquals(
                PlayerRig.STREAM.channel,
                rig.nowPlaying.pictureClock.picture.value
                    ?.channel,
            )
            rig.emit(EngineState.Buffering)
            assertEquals(date to PictureMotion.LOADING, rig.shown)
            rig.emit(EngineState.Playing)
            rig.shows(date + 1.seconds)
            rig.emit(EngineState.Paused)
            assertEquals(date + 1.seconds to PictureMotion.PAUSED, rig.shown)
            rig.wait(60.seconds)
            assertEquals(date + 1.seconds to PictureMotion.PAUSED, rig.shown)
        }

    @Test
    fun aDateThatIsNotRepeatedIsGone() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.shows(date)
            rig.wait(4.seconds)
            assertEquals(date to PictureMotion.MOVING, rig.shown)
            rig.wait(1.seconds)
            assertEquals(null to PictureMotion.MOVING, rig.shown)
            rig.shows(date + 9.seconds)
            assertEquals(date + 9.seconds to PictureMotion.MOVING, rig.shown)
        }

    /** A new load of the same channel: the last picture is what the viewer has seen. */
    @Test
    fun aReloadKeepsThePlace() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.shows(date)
            rig.run { reload() }
            assertEquals(date to PictureMotion.LOADING, rig.shown)
        }

    @Test
    fun anotherChannelStartsWithoutOne() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.shows(date)
            val channels = mutableListOf<Pair<String?, Instant?>>()
            backgroundScope.launch {
                rig.nowPlaying.pictureClock.picture
                    .collect { channels += it?.channel?.login to it?.date }
            }
            runCurrent()
            rig.open(PlayerRig.OTHER)
            assertEquals(null to PictureMotion.LOADING, rig.shown)
            assertEquals(
                emptyList(),
                channels.filter { it.first == PlayerRig.OTHER.channel.login && it.second != null },
            )
        }

    @Test
    fun aStoppedStreamHasNoPicture() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.shows(date)
            rig.run { stop() }
            assertNull(rig.shown)
        }

    @Test
    fun aStreamThatCannotBePlayedHasNoPicture() =
        runTest {
            val rig = PlayerRig(this)
            rig.source.next = { Outcome.Failure(LurkError.SchemaChanged) }
            rig.open()
            assertNull(rig.shown)
        }

    /** It stands still while the service is asked, and is gone once it says so. */
    @Test
    fun aStreamThatIsOverHasNoPicture() =
        runTest {
            val rig = PlayerRig(this)
            val answer = CompletableDeferred<Unit>()
            rig.live = {
                answer.await()
                Outcome.Success(false)
            }
            rig.watch()
            rig.shows(date)
            rig.emit(EngineState.Ended)
            assertEquals(date to PictureMotion.LOADING, rig.shown)
            answer.complete(Unit)
            rig.wait(1.seconds)
            assertEquals(Phase.Ended, rig.state.phase)
            assertNull(rig.shown)
        }

    @Test
    fun tellsOfTheNewestPiece() =
        runTest {
            val rig = PlayerRig(this)
            val pieces = mutableListOf<NewestPiece>()
            val others = mutableListOf<NewestPiece>()
            backgroundScope.launch {
                rig.nowPlaying.pictureClock
                    .newest(PlayerRig.STREAM.channel)
                    .collect { pieces += it }
            }
            backgroundScope.launch {
                rig.nowPlaying.pictureClock
                    .newest(PlayerRig.OTHER.channel)
                    .collect { others += it }
            }
            rig.watch()
            rig.loadMedia()
            rig.loadMedia()
            assertEquals(List(2) { PlayerRig.SEGMENT_START + 8.seconds }, pieces.map { it.end })
            assertEquals(0, others.size)
        }
}
