package io.github.kemurixd.lurk.android.tv

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.browse.TvBrowse
import io.github.kemurixd.lurk.android.tv.following.TvFollowing
import io.github.kemurixd.lurk.android.tv.spotlight.TvSpotlight
import io.github.kemurixd.lurk.feature.common.TvBackStep

/**
 * The pages with the menu beside them, and over them while it is open.
 *
 * For the system the whole frame is the one thing with the focus, so no key is lost while cards come and go. What the
 * viewer sees focused is up to [model]. [now] is the time in milliseconds, and [keyTime] a clock for how long a key is
 * held.
 */
@Composable
internal fun TvFrame(
    model: TvModel,
    now: () -> Long,
    modifier: Modifier = Modifier,
    keyTime: () -> Long = SystemClock::uptimeMillis,
) {
    val keys = remember(model) { TvKeys(model, keyTime) }
    val focus = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    // The system may take the focus away, for example with a window of its own.
    val isActive = !model.isWatching
    LaunchedEffect(hasFocus, isActive) { if (!hasFocus && isActive) focus.requestFocus() }
    // Also for a stream whose page isn't there yet. Once it is, it comes first.
    BackHandler(enabled = model.back != TvBackStep.EXIT, model::goBack)
    Box(
        modifier
            .fillMaxSize()
            .background(Tokens.color.background)
            .focusRequester(focus)
            .onFocusChanged { hasFocus = it.isFocused }
            .onKeyEvent(keys::on)
            .focusTarget(),
    ) {
        FramesLater(Later.PAGE, model) {
            when (model.place) {
                TvPlace.SPOTLIGHT -> TvSpotlight(model, now)
                TvPlace.FOLLOWING -> TvFollowing(model)
                else -> TvBrowse(model, now)
            }
        }
        FramesLater(Later.MENU, model) { if (model.flight.cleared < PIECES - 1) Rail(model) }
    }
}
