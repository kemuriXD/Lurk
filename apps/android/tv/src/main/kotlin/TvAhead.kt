package io.github.kemurixd.lurk.android.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val NANOS_PER_MILLI = 1_000_000L

/**
 * The cards of a list that are built now. What can be [seen] is there at once. The rest of what is [wanted] follows
 * card by card, each in a frame of its own and only once the movement has ended: a slow TV takes as long for one card
 * as for a whole frame. What is no longer wanted goes the same way.
 *
 * It doesn't wait for the end of the movement when fewer than [spare] cards are left beyond those in view, since the
 * next press would need them. Lists on one page share their [turns].
 *
 * A list that comes back from a stream has only the [chosen] card at first. What else can be seen follows it card by
 * card once the stream [isLanded], or at once with a step through the list.
 */
@Composable
internal fun rememberBuilt(
    wanted: IntRange,
    seen: IntRange,
    spare: Int,
    turns: BuildTurns,
    chosen: Int = seen.first,
    isLanded: () -> Boolean = { true },
): IntRange {
    val cards = remember { BuiltCards(seen.takeIf { chosen in it && !isLanded() }) }
    val built = cards.at(seen, wanted, spare, chosen)
    val landed by rememberUpdatedState(isLanded)
    LaunchedEffect(wanted, seen) {
        if (cards.isComing(seen)) snapshotFlow { landed() }.first { it }
        while (cards.isComing(seen)) {
            turns.next()
            cards.step(seen)
        }
        if (built.reaches(seen, wanted, spare)) awaitMovement()
        while (cards.range != wanted) {
            turns.next()
            cards.step(wanted)
        }
    }
    return built
}

/** What is built how many frames after a stream has been left. The cards and the big channel follow their page. */
internal object Later {
    const val PAGE = 3
    const val MENU = 5
    const val CARDS = 4
    const val BIG_CHANNEL = 6
}

/** In how many pieces the lists are taken away once a stream is open: the cards in all but the last. */
internal const val PIECES = 6

/** Those of these cards that are still there while the lists are taken away. */
internal fun Iterable<Int>.without(cleared: Int): List<Int> = filter { it % (PIECES - 1) >= cleared }

/**
 * The [content] is built only so many [frames] after what is around it when the page comes back from a stream. Between
 * two pieces there is a frame without any, so that the picture on its way moves on.
 */
@Composable
internal fun FramesLater(
    frames: Int,
    model: TvModel,
    content: @Composable () -> Unit,
) {
    var isTime by remember { mutableStateOf(!model.flight.isReturning) }
    if (isTime) {
        content()
    } else {
        LaunchedEffect(Unit) {
            repeat(frames - 1) { withFrameNanos {} }
            withFrameNanos { isTime = true }
        }
    }
}

/** Lets one card of a page be built, or taken away, in each frame. */
internal class BuildTurns {
    private val turn = Mutex()

    suspend fun next() = turn.withLock { withFrameNanos {} }
}

private class BuiltCards(
    private val coming: IntRange?,
) {
    private var steps by mutableIntStateOf(0)
    var range: IntRange = IntRange.EMPTY
        private set

    /** Whether some of what can be [seen] is still to follow. */
    fun isComing(seen: IntRange): Boolean = seen == coming && !range.covers(seen)

    fun at(
        seen: IntRange,
        wanted: IntRange,
        spare: Int,
        chosen: Int,
    ): IntRange {
        // Only a step makes the list be composed again. Taking in what it asks for itself doesn't.
        steps
        range =
            when {
                !isComing(seen) -> range.takingIn(seen, wanted, spare)
                range.isEmpty() -> chosen..chosen
                else -> minOf(range.first, chosen)..maxOf(range.last, chosen)
            }
        return range
    }

    fun step(wanted: IntRange) {
        range = range.nearer(wanted)
        steps++
    }
}

private fun IntRange.covers(other: IntRange) = other.isEmpty() || (first <= other.first && last >= other.last)

/** With everything that can be [seen], and without what is more than [spare] away from what is [wanted]. */
internal fun IntRange.takingIn(
    seen: IntRange,
    wanted: IntRange,
    spare: Int,
): IntRange {
    val kept = maxOf(first, wanted.first - spare)..minOf(last, wanted.last + spare)
    return when {
        kept.isEmpty() -> seen

        seen.isEmpty() -> kept

        // Not beside each other: the list has leapt.
        kept.last < seen.first - 1 || kept.first > seen.last + 1 -> seen

        else -> minOf(kept.first, seen.first)..maxOf(kept.last, seen.last)
    }
}

/** One card closer to what is [wanted]. New ones come first, and those further on before those further back. */
internal fun IntRange.nearer(wanted: IntRange): IntRange =
    when {
        wanted.isEmpty() -> IntRange.EMPTY
        isEmpty() -> wanted.first..wanted.first
        last < wanted.last -> first..last + 1
        first > wanted.first -> first - 1..last
        last > wanted.last -> first..last - 1
        first < wanted.first -> first + 1..last
        else -> wanted
    }

private fun IntRange.reaches(
    seen: IntRange,
    wanted: IntRange,
    spare: Int,
): Boolean =
    seen.isEmpty() ||
        (first <= maxOf(seen.first - spare, wanted.first) && last >= minOf(seen.last + spare, wanted.last))

/** Waits as long as the lists take for a step. With the system's animations off that is no time at all. */
private suspend fun awaitMovement() {
    val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
    val start = withFrameNanos { it }
    val nanos = STEP_MILLIS * NANOS_PER_MILLI * scale
    while (withFrameNanos { it } - start < nanos) Unit
}
