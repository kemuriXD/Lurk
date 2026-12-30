package io.github.kemurixd.lurk.android.common.app.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.player.NowPlaying
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchViewModel
import org.koin.compose.currentKoinScope

/** Asks [watch] for the [next] stream, and calls [onOpen] when it has. */
@Composable
fun OpenNext(
    watch: WatchViewModel,
    next: Stream?,
    onOpen: () -> Unit,
) {
    val opened by rememberUpdatedState(onOpen)
    LaunchedEffect(watch, next) {
        if (next == null) return@LaunchedEffect
        watch.onIntent(WatchIntent.Open(next))
        opened()
    }
}

/** Says whether a stream is playing. Asking builds the player, so an app that is only just opening shouldn't. */
@Composable
fun rememberIsPlaying(): () -> Boolean {
    val koin = currentKoinScope()
    return remember(koin) {
        {
            koin
                .get<NowPlaying>()
                .state.value
                .let { it.stream != null && !it.paused }
        }
    }
}
