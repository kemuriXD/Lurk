package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A row can take a little longer than a frame of a fast display. The one after it is left free to make up for that. */
private const val FRAMES_PER_TURN = 2

/**
 * One row of a list. A screenful of rows takes several frames to build, and the opening would stand still for as long.
 * So while its logo hides the page, each row is only [waiting] until its turn comes. [waiting] is never seen and
 * should be as high as the row. At any other time [content] is there at once.
 */
@Composable
fun InTurn(
    waiting: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val turns = LocalTurns.current
    var built by remember { mutableStateOf(turns.over) }
    if (built) {
        content()
    } else {
        waiting()
        LaunchedEffect(turns) {
            turns.await()
            built = true
        }
    }
}

/** Gives out turns one after the other until it is [over], and from then on as many as are asked for. */
internal class Turns(
    over: Boolean,
) {
    private val next = Mutex()

    var over = over
        private set

    suspend fun await() {
        next.withLock { repeat(FRAMES_PER_TURN) { if (!over) withFrameNanos {} } }
    }

    fun end() {
        over = true
    }
}

internal val LocalTurns = staticCompositionLocalOf { Turns(over = true) }
