package io.github.kemurixd.lurk.android.tv

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.setSingletonImageLoaderFactory
import io.github.kemurixd.lurk.android.common.app.player.Media3PlayerEngine
import io.github.kemurixd.lurk.android.common.app.player.Presence
import io.github.kemurixd.lurk.android.common.app.player.isOnItsWay
import io.github.kemurixd.lurk.android.common.app.player.rememberScreenAwake
import io.github.kemurixd.lurk.android.common.ui.OneDotClock
import io.github.kemurixd.lurk.android.common.ui.WithOpening
import io.github.kemurixd.lurk.android.common.ui.images.lurkImageLoader
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.common.ui.video.VideoSurface
import io.github.kemurixd.lurk.android.common.ui.video.VideoUnderPages
import io.github.kemurixd.lurk.android.common.ui.video.rememberVideoPlace
import io.github.kemurixd.lurk.android.common.ui.video.videoHole
import io.github.kemurixd.lurk.android.tv.spotlight.SpotlightPage
import io.github.kemurixd.lurk.android.tv.watch.TvWatch
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.SpotlightViewModel
import io.github.kemurixd.lurk.feature.browse.TopLiveViewModel
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.player.NowPlaying
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchViewModel
import org.koin.compose.currentKoinScope
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock

private const val WIDTH = 960f
private const val HEIGHT = 540f

/** Everything the app shows on a TV. */
@Composable
fun TvApp(modifier: Modifier = Modifier) {
    setSingletonImageLoaderFactory { lurkImageLoader(it) }
    LurkTheme { Screens(modifier.testTag("tv")) }
}

@Composable
private fun Screens(
    modifier: Modifier = Modifier,
    lists: TopLiveViewModel = koinViewModel(),
    spotlight: SpotlightViewModel = koinViewModel(),
    model: TvModel =
        viewModel {
            val page = SpotlightPage(spotlight.state.value, spotlight::onIntent)
            TvModel(lists.state.value, lists::onIntent, page, SystemClock::elapsedRealtime)
        },
) {
    val koin = currentKoinScope()
    // The player is built for the first stream, not while the app opens. From then on this window keeps it.
    var watched by remember { mutableStateOf(model.isWatching) }
    var next by remember { mutableStateOf<Stream?>(null) }
    val watch = if (watched) koinViewModel<WatchViewModel>() else null
    LaunchedEffect(watch, next) {
        val stream = next ?: return@LaunchedEffect
        watch?.onIntent(WatchIntent.Open(stream))
        if (watch != null) next = null
    }
    SideEffect {
        model.onWatch = {
            next = it
            watched = true
        }
        model.onLeaveStream = { watch?.onIntent(WatchIntent.Close) }
        // Asked for only after time away, so that opening the app doesn't build the player.
        model.isPlaying = {
            koin
                .get<NowPlaying>()
                .state.value
                .let { it.stream != null && !it.paused }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    TvRoot(
        model,
        // Only while the screen is visible, which is also when a list refreshes by itself.
        follow = { place ->
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                when (place) {
                    TvPlace.SPOTLIGHT -> spotlight.state.collect(model::showSpotlight)
                    TvPlace.BROWSE -> lists.state.collect(model::show)
                    else -> Unit
                }
            }
        },
        now = System::currentTimeMillis,
        modifier,
    ) { if (watch != null) Watching(watch, onLeave = model::streamClosed) }
    // After the frame, which may close the stream that would otherwise play on here after a long time away.
    if (watch != null) Presence(watch::onIntent)
}

@Composable
private fun Watching(
    model: WatchViewModel,
    onLeave: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val stream = state.stream?.key
    // It can also be stopped from outside the app. Before it is open there is none either.
    var isOpen by remember { mutableStateOf(false) }
    val leave by rememberUpdatedState(onLeave)
    LaunchedEffect(stream) {
        if (stream != null) {
            isOpen = true
        } else if (isOpen) {
            leave()
        }
    }
    val place = rememberVideoPlace()
    val clock = koinInject<Clock>()
    var hasPicture by remember(stream) { mutableStateOf(false) }
    rememberScreenAwake(playing = state.view.isOnItsWay)
    VideoUnderPages(place, video = { Picture(stream, onPicture = { hasPicture = it }) }) {
        TvWatch(state, model::onIntent, onLeave, hasPicture, clock::now, videoModifier = Modifier.videoHole(place))
    }
}

@Composable
private fun Picture(
    stream: String?,
    onPicture: (Boolean) -> Unit,
) {
    val player by koinInject<Media3PlayerEngine>().player.collectAsStateWithLifecycle()
    VideoSurface(player, stream, onPicture)
}

/**
 * The menu and its pages, [stream] in their place while one is open, and the opening over everything. [stream] takes
 * the focus and Back for itself and ends with [TvModel.streamClosed]. [follow] hands on what a place shows while it
 * runs.
 */
@Composable
internal fun TvRoot(
    model: TvModel,
    follow: suspend (TvPlace) -> Unit,
    now: () -> Long,
    modifier: Modifier = Modifier,
    stream: @Composable () -> Unit,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.wentAway() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.cameBack() }
    val place = model.followed
    val following by rememberUpdatedState(follow)
    LaunchedEffect(place) { if (place != null) following(place) }
    AtDesignSize {
        WithOpening(modifier.fillMaxSize().background(Tokens.color.background), onEnd = model::openingEnded) {
            // The lists are gone while a stream is open, so that nothing is loaded or drawn behind it.
            OneDotClock { if (model.isWatching) stream() else TvFrame(model, now) }
        }
    }
}

/**
 * Every TV shows the same 960 by 540, however large its picture is and whatever it calls itself. The sizes are made to
 * be read from the sofa, and rows that grew with larger text would no longer come to rest where they should.
 */
@Composable
private fun AtDesignSize(content: @Composable () -> Unit) {
    val window = LocalWindowInfo.current.containerSize
    val fits = minOf(window.width / WIDTH, window.height / HEIGHT)
    val density = Density(if (fits > 0) fits else LocalDensity.current.density, fontScale = 1f)
    CompositionLocalProvider(LocalDensity provides density, content = content)
}
