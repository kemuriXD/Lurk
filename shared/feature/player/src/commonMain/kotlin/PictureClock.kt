package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.playback.NewestPiece
import io.github.kemurixd.lurk.playback.PlaybackSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What is on screen of [channel]. [date] is null while the stream doesn't say. Every report is one of its own. */
@OptIn(ExperimentalObjCRefinement::class)
@HiddenFromObjC
class Picture internal constructor(
    val channel: ChannelRef,
    val date: Instant?,
    val motion: PictureMotion,
)

@OptIn(ExperimentalObjCRefinement::class)
@HiddenFromObjC
enum class PictureMotion { MOVING, LOADING, PAUSED }

/**
 * Where the picture is by the dates of its stream, and how new that stream is, for what has to keep in step with both.
 * [NowPlaying] hands it each playback. Written on the main dispatcher only.
 */
@OptIn(ExperimentalObjCRefinement::class)
@HiddenFromObjC
class PictureClock internal constructor(
    private val engine: PlayerEngine,
) {
    private class Listed(
        val channel: ChannelRef,
        val piece: NewestPiece,
    )

    private val mutablePicture = MutableStateFlow<Picture?>(null)

    /** Null while nothing plays, and once the stream is over or can't be played. */
    val picture: StateFlow<Picture?> = mutablePicture.asStateFlow()

    private val listed = MutableStateFlow<Listed?>(null)

    /** The newest piece of [channel]'s stream, each time a playlist has come. */
    fun newest(channel: ChannelRef): Flow<NewestPiece> =
        listed.filterNotNull().filter { it.channel == channel }.map { it.piece }

    /** A stream is being opened. When it is the same one again, what was on screen still is. */
    internal fun begin(channel: ChannelRef) {
        val date = mutablePicture.value?.takeIf { it.channel == channel }?.date
        mutablePicture.value = Picture(channel, date, PictureMotion.LOADING)
    }

    internal fun follow(
        playback: Playback,
        session: PlaybackSession,
    ) {
        val channel = playback.stream.channel
        playback.scope.launch { session.newest.filterNotNull().collect { listed.value = Listed(channel, it) } }
    }

    /** Once the engine has the stream, so that it says nothing of the one before. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun follow(playback: Playback) {
        val channel = playback.stream.channel
        val reports = merge(engine.state.map { null }, engine.playhead)
        playback.scope.launch {
            reports.collectLatest { reported ->
                val motion = engine.state.value.motion()
                mutablePicture.value = Picture(channel, reported ?: mutablePicture.value?.date, motion)
                if (motion == PictureMotion.MOVING) {
                    // The engine reports once a second, unless the stream has no dates any more.
                    delay(DATE_LASTS)
                    mutablePicture.value = Picture(channel, date = null, motion)
                }
                awaitCancellation()
            }
        }
    }

    /** Nothing moves for now, and the stream is about to be loaded again. */
    internal fun stand() {
        mutablePicture.update { it?.let { last -> Picture(last.channel, last.date, PictureMotion.LOADING) } }
    }

    /** A stream that is over takes its picture with it. One that may come back only stands still. */
    internal fun onPhase(phase: Phase) {
        when (phase) {
            Phase.Ended, Phase.Offline, is Phase.Failed -> end()
            else -> Unit
        }
    }

    internal fun end() {
        mutablePicture.value = null
    }

    private fun EngineState.motion(): PictureMotion =
        when (this) {
            EngineState.Playing -> PictureMotion.MOVING
            EngineState.Paused -> PictureMotion.PAUSED
            EngineState.Idle, EngineState.Buffering, EngineState.Ended, is EngineState.Failed -> PictureMotion.LOADING
        }

    private companion object {
        val DATE_LASTS = 5.seconds
    }
}
