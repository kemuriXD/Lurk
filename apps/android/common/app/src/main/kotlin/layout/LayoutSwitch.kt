package io.github.kemurixd.lurk.android.common.app.layout

import android.content.Context
import android.content.Intent
import com.jakewharton.processphoenix.ProcessPhoenix
import io.github.kemurixd.lurk.android.common.app.player.PlaybackService
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.feature.player.NowPlaying
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Lets the viewer pick the layout themselves, for a settings page in either one.
 *
 * The core is started for one layout and keeps it, so a change starts the whole app again rather than swap the screens
 * over a core that still refreshes for the other layout.
 */
class LayoutSwitch internal constructor(
    private val context: Context,
    private val shown: AppLayout,
    private val nowPlaying: NowPlaying,
    private val scope: CoroutineScope,
    private val dispatchers: DispatcherProvider,
    private val restart: () -> Unit = { ProcessPhoenix.triggerRebirth(context) },
) {
    private val saved = LayoutChoice(context)

    /** What the viewer chose, or null while the device decides. */
    val choice: AppLayout? get() = saved.saved

    /**
     * Saves [choice], null to let the device decide again. If that means the other layout, playback stops and the app
     * starts again in it. Returns false, with everything left running, if the choice couldn't be saved.
     */
    fun choose(choice: AppLayout?): Boolean {
        if (!saved.save(choice)) return false
        if (appLayout(context) != shown) startAgain()
        return true
    }

    private fun startAgain() {
        nowPlaying.stop()
        // The stop is queued for the main thread too, so this comes after it.
        scope.launch(dispatchers.main) {
            // Otherwise the system sees a running service die with the app and starts it again.
            context.stopService(Intent(context, PlaybackService::class.java))
            restart()
        }
    }
}
