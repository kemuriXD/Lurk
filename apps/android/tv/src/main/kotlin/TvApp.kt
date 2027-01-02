package io.github.kemurixd.lurk.android.tv

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import io.github.kemurixd.lurk.android.common.app.ChatSource
import io.github.kemurixd.lurk.android.common.app.player.Media3PlayerEngine
import io.github.kemurixd.lurk.android.common.app.player.OpenNext
import io.github.kemurixd.lurk.android.common.app.player.Presence
import io.github.kemurixd.lurk.android.common.app.player.ShownStream
import io.github.kemurixd.lurk.android.common.app.player.isOnItsWay
import io.github.kemurixd.lurk.android.common.app.player.rememberIsPlaying
import io.github.kemurixd.lurk.android.common.app.player.rememberScreenAwake
import io.github.kemurixd.lurk.android.common.ui.FlightLayer
import io.github.kemurixd.lurk.android.common.ui.OneDotClock
import io.github.kemurixd.lurk.android.common.ui.WithOpening
import io.github.kemurixd.lurk.android.common.ui.images.lurkImageLoader
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.common.ui.video.VideoPlace
import io.github.kemurixd.lurk.android.common.ui.video.VideoSurface
import io.github.kemurixd.lurk.android.common.ui.video.rememberVideoPlace
import io.github.kemurixd.lurk.android.common.ui.video.videoHole
import io.github.kemurixd.lurk.android.tv.spotlight.SpotlightPage
import io.github.kemurixd.lurk.android.tv.watch.TvChat
import io.github.kemurixd.lurk.android.tv.watch.TvWatch
import io.github.kemurixd.lurk.android.tv.watch.rememberChatRemote
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.SpotlightViewModel
import io.github.kemurixd.lurk.feature.browse.TopLiveViewModel
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    // The player is built for the first stream, not while the app opens. From then on this window keeps it.
    var watched by remember { mutableStateOf(model.isWatching) }
    var next by remember { mutableStateOf<Stream?>(null) }
    val watch = if (watched) koinViewModel<WatchViewModel>() else null
    var hasChat by rememberSaveable { mutableStateOf(true) }
    if (watch != null) OpenNext(watch, next, onOpen = { next = null })
    val shown = remember { ShownStream() }
    val stop = rememberStopSoon { watch?.onIntent(WatchIntent.Close) }
    val isPlaying = rememberIsPlaying()
    SideEffect {
        model.onWatch = {
            stop.now()
            shown.opens()
            next = it
            watched = true
        }
        model.onLeaveStream = {
            // One that was only just pressed isn't opened any more.
            next = null
            watch?.onIntent(WatchIntent.Close)
        }
        model.isPlaying = isPlaying
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val videoPlace = rememberVideoPlace(fillsPages = true)
    val isWithStream = model.flight.isOpen || model.flight.isFlying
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
        videoPlace,
        shown,
        video = { if (shown.state != null && isWithStream) Picture(shown) },
    ) {
        if (watch != null) {
            Watching(
                shown,
                model,
                onIntent = { if (it == WatchIntent.Close) stop.soon() else watch.onIntent(it) },
                videoPlace,
                hasChat,
                onChat = { hasChat = !hasChat },
            )
        }
    }
    if (watch != null) {
        Following(watch, shown, model)
        // After the frame, which may close the stream that would otherwise play on here after a long time away.
        Presence(watch::onIntent)
    }
}

/** Keeps [shown] and [model] at what [watch] says. The stream can also be stopped from outside the app. */
@Composable
private fun Following(
    watch: WatchViewModel,
    shown: ShownStream,
    model: TvModel,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(watch, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            watch.state.collect { state ->
                state.stream?.let { model.flight.shows(it.thumbnailUrl, it.key) }
                if (!shown.show(state)) model.streamClosed()
            }
        }
    }
}

private const val STOP_AFTER = 50L

/**
 * Stops the stream when the first frame of the way back is out. What the player has to do for it takes a slow TV as
 * long as that frame, and the picture should move as soon as the key is pressed.
 */
private class StopSoon(
    private val scope: CoroutineScope,
    private val stop: State<() -> Unit>,
) {
    private var waiting: Job? = null

    fun soon() {
        waiting =
            scope.launch {
                delay(STOP_AFTER)
                waiting = null
                stop.value()
            }
    }

    /** Before anything else is asked of the player, and before this window goes. */
    fun now() {
        waiting?.let {
            it.cancel()
            waiting = null
            stop.value()
        }
    }
}

@Composable
private fun rememberStopSoon(stop: () -> Unit): StopSoon {
    val scope = rememberCoroutineScope()
    val latest = rememberUpdatedState(stop)
    val soon = remember(scope) { StopSoon(scope, latest) }
    DisposableEffect(soon) { onDispose { soon.now() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { soon.now() }
    return soon
}

/** The page of the stream that is [shown], also on the way back from it. */
@Composable
private fun Watching(
    shown: ShownStream,
    model: TvModel,
    onIntent: (WatchIntent) -> Unit,
    place: VideoPlace,
    hasChat: Boolean,
    onChat: () -> Unit,
) {
    val state = shown.state ?: return
    val clock = koinInject<Clock>()
    val chat = koinInject<ChatSource>().chat()
    val chatRemote = rememberChatRemote(chat)
    val flight = model.flight
    rememberScreenAwake(playing = flight.isOpen && state.view.isOnItsWay)
    key(shown.id) {
        TvWatch(
            state,
            onIntent,
            onLeave = model::streamClosed,
            shown.hasPicture,
            clock::now,
            videoModifier = Modifier.videoHole(place),
            isActive = flight.isOpen,
            isOnItsWay = { flight.isBetween },
            hasChat = hasChat,
            onChat = onChat,
            chatRemote = chatRemote,
            chat = { TvChat(chat, clock::now, it, chatRemote) },
        )
    }
}

@Composable
private fun Picture(shown: ShownStream) {
    val player by koinInject<Media3PlayerEngine>().player.collectAsStateWithLifecycle()
    VideoSurface(player, shown.id, onPicture = { shown.hasPicture = it })
}

/**
 * The menu and its pages, [stream] in their place while one is open, and the opening over everything. [stream] takes
 * the focus and Back for itself and ends with [TvModel.streamClosed]. It has its [video] at [videoPlace], and [shown]
 * knows whether that has a picture. [follow] hands on what a place shows while it runs.
 */
@Composable
internal fun TvRoot(
    model: TvModel,
    follow: suspend (TvPlace) -> Unit,
    now: () -> Long,
    modifier: Modifier = Modifier,
    videoPlace: VideoPlace = rememberVideoPlace(fillsPages = true),
    shown: ShownStream? = null,
    video: @Composable () -> Unit = {},
    stream: @Composable () -> Unit,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.wentAway() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.cameBack() }
    val place = model.followed
    val following by rememberUpdatedState(follow)
    LaunchedEffect(place) { if (place != null) following(place) }
    AtDesignSize {
        WithOpening(modifier.fillMaxSize().background(Tokens.color.background), onEnd = model::openingEnded) {
            OneDotClock {
                FlightLayer(
                    model.flight,
                    videoPlace,
                    model.places,
                    corner = SpaceTokens.Tv.pictureCorner,
                    hasVideo = shown?.hasVideo == true,
                    video,
                    list = { TvFrame(model, now) },
                ) { stream() }
            }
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
