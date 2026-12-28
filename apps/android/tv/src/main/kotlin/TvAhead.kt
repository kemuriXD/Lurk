package io.github.kemurixd.lurk.android.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.currentCoroutineContext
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
 */
@Composable
internal fun rememberBuilt(
    wanted: IntRange,
    seen: IntRange,
    spare: Int,
    turns: BuildTurns,
): IntRange {
    val cards = remember { BuiltCards() }
    val built = cards.at(seen, wanted, spare)
    LaunchedEffect(wanted, seen) {
        if (built.reaches(seen, wanted, spare)) awaitMovement()
        while (cards.range != wanted) {
            turns.next()
            cards.step(wanted)
        }
    }
    return built
}

/** Lets one card of a page be built, or taken away, in each frame. */
internal class BuildTurns {
    private val turn = Mutex()

    suspend fun next() = turn.withLock { withFrameNanos {} }
}

private class BuiltCards {
    private var steps by mutableIntStateOf(0)
    var range: IntRange = IntRange.EMPTY
        private set

    fun at(
        seen: IntRange,
        wanted: IntRange,
        spare: Int,
    ): IntRange {
        // Only a step makes the list be composed again. Taking in what it asks for itself doesn't.
        steps
        range = range.takingIn(seen, wanted, spare)
        return range
    }

    fun step(wanted: IntRange) {
        range = range.nearer(wanted)
        steps++
    }
}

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
