package io.github.kemurixd.lurk.android.phone

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.setSingletonImageLoaderFactory
import io.github.kemurixd.lurk.android.common.ui.images.lurkImageLoader
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.TopLiveViewModel
import io.github.kemurixd.lurk.feature.player.NowPlaying
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinViewModel

/**
 * The phone's and tablet's screens. [onOpenStream] is told which channel was pressed, for the player to show.
 */
@Composable
fun PhoneApp(
    modifier: Modifier = Modifier,
    onOpenStream: (Stream) -> Unit = {},
) {
    setSingletonImageLoaderFactory { lurkImageLoader(it) }
    LurkTheme {
        WithOpening(modifier.testTag("phone")) {
            val model = koinViewModel<TopLiveViewModel>()
            // Only while the screen is visible, which is also when the lists refresh by themselves.
            val live by model.state.collectAsStateWithLifecycle()
            val places = rememberPhonePlaces()
            val koin = getKoin()
            FreshStart(
                places,
                // Asked for only after time away, so that opening the app doesn't build the player.
                playing = {
                    koin
                        .get<NowPlaying>()
                        .state.value
                        .let { it.stream != null && !it.paused }
                },
                now = SystemClock::elapsedRealtime,
            )
            PhoneFrame(live, onIntent = model::onIntent, onOpenStream = onOpenStream, places = places)
        }
    }
}
