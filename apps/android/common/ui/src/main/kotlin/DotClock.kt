package io.github.kemurixd.lurk.android.common.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val STEP_MILLIS = 100L

/** How many steps the ring of a dot takes until it starts again. */
internal const val DOT_STEPS = 20

/**
 * Lets all live dots inside beat to one clock, so that a page wakes ten times a second however many it shows. It goes
 * around each page once. Without a moving dot there is no clock, nor while the app can't be seen.
 */
@Composable
fun OneDotClock(content: @Composable () -> Unit) = OneDotClock(woken = {}, content)

/** Lets a test count how often the clock wakes the app. */
@Composable
internal fun OneDotClock(
    woken: () -> Unit,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clock = remember(context, scope) { DotClock(context, scope, woken) }
    LifecycleStartEffect(clock) {
        clock.start()
        onStopOrDispose { clock.stop() }
    }
    CompositionLocalProvider(LocalDotClock provides clock, content)
}

/** Null outside of a page. A dot has its own clock there. */
internal val LocalDotClock = staticCompositionLocalOf<DotClock?> { null }

internal class DotClock(
    private val context: Context,
    private val scope: CoroutineScope,
    private val woken: () -> Unit = {},
) {
    /**
     * Where the rings are in their beat, or null while they stand still at the size drawn in the designs. To be read in
     * layers only, so that a step neither composes nor draws anything.
     */
    var step by mutableStateOf<Int?>(null)
        private set

    private val dots = mutableSetOf<Any>()
    private var started = false
    private var ticking: Job? = null

    fun start() {
        started = true
        tick()
    }

    fun stop() {
        started = false
        ticking?.cancel()
    }

    fun join(dot: Any) {
        dots += dot
        tick()
    }

    fun leave(dot: Any) {
        dots -= dot
        if (dots.isEmpty()) ticking?.cancel()
    }

    private fun tick() {
        if (!started || dots.isEmpty() || ticking?.isActive == true) return
        ticking =
            scope.launch {
                while (motionAllowed()) {
                    val now = withFrameMillis { now -> now.also { step = ((it / STEP_MILLIS) % DOT_STEPS).toInt() } }
                    woken()
                    delay(STEP_MILLIS - now % STEP_MILLIS)
                }
                step = null
            }
    }

    private fun motionAllowed(): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
}
