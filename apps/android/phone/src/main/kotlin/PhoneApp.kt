package io.github.kemurixd.lurk.android.phone

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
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
import io.github.kemurixd.lurk.android.common.ui.PlacesOnScreen
import io.github.kemurixd.lurk.android.common.ui.PreviewFlight
import io.github.kemurixd.lurk.android.common.ui.WithOpening
import io.github.kemurixd.lurk.android.common.ui.images.lurkImageLoader
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.video.VideoPlace
import io.github.kemurixd.lurk.android.common.ui.video.VideoSurface
import io.github.kemurixd.lurk.android.common.ui.video.rememberVideoPlace
import io.github.kemurixd.lurk.android.common.ui.video.videoHole
import io.github.kemurixd.lurk.android.phone.watch.PhoneChat
import io.github.kemurixd.lurk.android.phone.watch.WatchScreen
import io.github.kemurixd.lurk.android.phone.watch.Way
import io.github.kemurixd.lurk.android.phone.watch.isPhone
import io.github.kemurixd.lurk.android.phone.watch.rememberTurning
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.TopLiveViewModel
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock

/** How far above the middle of the screen the opening's logo sits. */
internal val LOGO_RAISE = 32.dp

/** How long the picture is on its way between its card and the player. */
private const val FLIGHT_MILLIS = 240

/** The phone's and tablet's screens: the lists, and the stream that is opened from them. */
@Composable
fun PhoneApp(modifier: Modifier = Modifier) {
    setSingletonImageLoaderFactory { lurkImageLoader(it) }
    LurkTheme {
        var opening by remember { mutableStateOf(true) }
        if (opening) FastestFrames()
        WithOpening(modifier.testTag("phone"), raise = LOGO_RAISE, onEnd = { opening = false }) {
            Screens()
        }
    }
}

@Composable
private fun Screens() {
    // The player is built for the first stream, not while the app opens. From then on this window keeps it.
    var watched by rememberSaveable { mutableStateOf(false) }
    var next by remember { mutableStateOf<Stream?>(null) }
    val watch = if (watched) koinViewModel<WatchViewModel>() else null
    if (watch != null) OpenNext(watch, next, onOpen = { next = null })
    val shown = remember { ShownStream() }
    val pictures = remember { PlacesOnScreen() }
    // A stream that was open before the system built this window anew still is.
    val flight =
        remember {
            PreviewFlight(millis = FLIGHT_MILLIS).apply { if (watch?.state?.value?.stream != null) land(open = true) }
        }
    val places = rememberPhonePlaces()
    FreshStart(
        places,
        playing = rememberIsPlaying(),
        now = SystemClock::elapsedRealtime,
        onFresh = {
            watch?.onIntent(WatchIntent.Close)
            flight.land(open = false)
        },
    )
    // After the fresh start, which may close the stream that would otherwise play on here.
    if (watch != null) Presence(watch::onIntent)
    val turning = rememberTurning(watching = flight.isOpen)
    var size by remember { mutableStateOf(IntSize.Zero) }
    val isPhone = isPhone()
    val close = {
        val channel = flight.channel as? String
        // The lists of a phone are upright, so on one that lies sideways the card is somewhere else.
        val card = channel?.takeIf { !isPhone || size.width <= size.height }
        flight.close { card?.let(pictures::of) }
    }
    val place = rememberVideoPlace()
    OneDotClock {
        FlightLayer(
            flight,
            place,
            pictures,
            corner = SpaceTokens.Phone.pictureCorner,
            hasVideo = shown.hasVideo,
            video = { if (shown.state != null && (flight.isOpen || flight.isFlying)) Picture(shown) },
            list = {
                Lists(places) {
                    if (!flight.isOpen) {
                        flight.open(pictures.of(it.key), it.thumbnailUrl, it.key)
                        shown.opens()
                        next = it
                        watched = true
                    }
                }
            },
            Modifier.onSizeChanged { size = it },
        ) { if (watch != null) Watching(shown, flight, watch::onIntent, turning::to, place) }
    }
    // For a stream whose page isn't there yet. Once it is, it comes first.
    BackHandler(flight.isOpen) {
        next = null
        watch?.onIntent(WatchIntent.Close)
        close()
    }
    if (watch != null) Following(watch, shown, flight, onClose = close)
}

/** Keeps [shown] and [flight] at what [watch] says. The stream can also be stopped from outside the app. */
@Composable
private fun Following(
    watch: WatchViewModel,
    shown: ShownStream,
    flight: PreviewFlight,
    onClose: () -> Unit,
) {
    val closed by rememberUpdatedState(onClose)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(watch, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            watch.state.collect { state ->
                state.stream?.let { flight.shows(it.thumbnailUrl, it.key) }
                if (!shown.show(state)) closed()
            }
        }
    }
}

/** The lists are gone once a stream is open, so that nothing is loaded or drawn behind it; [places] remembers them. */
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

/** The page of the stream that is [shown], also on the way back from it. */
@Composable
private fun Watching(
    shown: ShownStream,
    flight: PreviewFlight,
    onIntent: (WatchIntent) -> Unit,
    onTurn: (Way) -> Unit,
    place: VideoPlace,
) {
    val state = shown.state ?: return
    val clock = koinInject<Clock>()
    val chat = koinInject<ChatSource>().chat()
    // Collected here but read further in: a turned phone stays connected, and new lines leave the page alone.
    val lines = chat.state.collectAsStateWithLifecycle()
    val settings = chat.settings.collectAsStateWithLifecycle()
    rememberScreenAwake(playing = flight.isOpen && state.view.isOnItsWay)
    key(shown.id) {
        WatchScreen(
            state,
            onIntent,
            onTurn,
            shown.hasPicture,
            now = clock::now,
            videoModifier = Modifier.videoHole(place),
            isActive = flight.isOpen,
            isOnItsWay = { flight.isBetween },
            chat = { PhoneChat(lines.value, settings.value, chat.onIntent, clock::now) },
        )
    }
}

@Composable
private fun Picture(shown: ShownStream) {
    val player by koinInject<Media3PlayerEngine>().player.collectAsStateWithLifecycle()
    VideoSurface(player, shown.id, onPicture = { shown.hasPicture = it })
}
