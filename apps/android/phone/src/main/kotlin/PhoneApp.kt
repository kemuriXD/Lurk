package io.github.kemurixd.lurk.android.phone

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.setSingletonImageLoaderFactory
import io.github.kemurixd.lurk.android.common.app.player.Media3PlayerEngine
import io.github.kemurixd.lurk.android.common.app.player.rememberScreenAwake
import io.github.kemurixd.lurk.android.common.ui.WithOpening
import io.github.kemurixd.lurk.android.common.ui.images.lurkImageLoader
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.video.VideoSurface
import io.github.kemurixd.lurk.android.common.ui.video.VideoUnderPages
import io.github.kemurixd.lurk.android.common.ui.video.rememberVideoPlace
import io.github.kemurixd.lurk.android.common.ui.video.videoHole
import io.github.kemurixd.lurk.android.phone.watch.Presence
import io.github.kemurixd.lurk.android.phone.watch.WatchScreen
import io.github.kemurixd.lurk.android.phone.watch.Way
import io.github.kemurixd.lurk.android.phone.watch.rememberTurning
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.TopLiveViewModel
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.player.NowPlaying
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import io.github.kemurixd.lurk.feature.player.WatchViewModel
import org.koin.compose.currentKoinScope
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock

/**
 * How far above the middle of the screen the opening's logo sits, the same as in the system's opening picture. Any
 * higher and the circle the system cuts its picture to would take the letter's corner off.
 */
internal val LOGO_RAISE = 28.5.dp

/** The phone's and tablet's screens: the lists, and the stream that is opened from them. */
@Composable
fun PhoneApp(modifier: Modifier = Modifier) {
    setSingletonImageLoaderFactory { lurkImageLoader(it) }
    LurkTheme {
        WithOpening(modifier.testTag("phone"), raise = LOGO_RAISE) {
            // The player is built for the first stream, not while the app opens. From then on this window keeps it.
            var watched by rememberSaveable { mutableStateOf(false) }
            var next by remember { mutableStateOf<Stream?>(null) }
            val watch = if (watched) koinViewModel<WatchViewModel>() else null
            LaunchedEffect(watch, next) {
                val stream = next ?: return@LaunchedEffect
                watch?.onIntent(WatchIntent.Open(stream))
                if (watch != null) next = null
            }
            val state = watch?.state?.collectAsStateWithLifecycle()?.value
            val places = rememberPhonePlaces()
            val koin = currentKoinScope()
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
                onFresh = { watch?.onIntent(WatchIntent.Close) },
            )
            // After the fresh start, which may close the stream that would otherwise play on here.
            if (watch != null) Presence(watch::onIntent)
            val turning = rememberTurning(watching = state?.stream != null)
            if (watch != null && state?.stream != null) {
                Watching(state, watch::onIntent, turning::to)
            } else {
                Lists(places) {
                    next = it
                    watched = true
                }
            }
        }
    }
}

/** The lists are gone while a stream is open, so that nothing is loaded or drawn behind it; [places] remembers them. */
@Composable
private fun Lists(
    places: PhonePlaces,
    onOpenStream: (Stream) -> Unit,
) {
    val model = koinViewModel<TopLiveViewModel>()
    // Only while the screen is visible, which is also when the lists refresh by themselves.
    val live by model.state.collectAsStateWithLifecycle()
    PhoneFrame(live, onIntent = model::onIntent, onOpenStream = onOpenStream, places = places)
}

@Composable
private fun Watching(
    state: WatchUiState,
    onIntent: (WatchIntent) -> Unit,
    onTurn: (Way) -> Unit,
) {
    val place = rememberVideoPlace()
    val clock = koinInject<Clock>()
    val stream = state.stream?.key
    var hasPicture by remember(stream) { mutableStateOf(false) }
    rememberScreenAwake(playing = state.view.isOnItsWay)
    VideoUnderPages(place, video = { Picture(stream, onPicture = { hasPicture = it }) }) {
        WatchScreen(state, onIntent, onTurn, hasPicture, videoModifier = Modifier.videoHole(place), now = clock::now)
    }
}

/** Playing or about to, so the screen has to stay on. */
private val WatchView.isOnItsWay: Boolean
    get() = this == WatchView.STARTING || this == WatchView.PLAYING || this == WatchView.RECONNECTING

@Composable
private fun Picture(
    stream: String?,
    onPicture: (Boolean) -> Unit,
) {
    val player by koinInject<Media3PlayerEngine>().player.collectAsStateWithLifecycle()
    VideoSurface(player, stream, onPicture)
}
