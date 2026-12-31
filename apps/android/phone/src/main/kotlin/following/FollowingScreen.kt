package io.github.kemurixd.lurk.android.phone.following

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.PageButton
import io.github.kemurixd.lurk.android.common.ui.PageMessage
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.common.ui.logo
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.MESSAGE_CLEARANCE
import io.github.kemurixd.lurk.android.phone.PageHeader
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.android.phone.browse.PullPage
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** Following without an account: what signing in gives, and a way on without it. */
@Composable
internal fun FollowingScreen(
    room: PaddingValues,
    onBrowse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val top = room.calculateTopPadding()
    // There is no list to load again before signing in exists.
    PullPage(refreshing = false, onRefresh = {}, enabled = false, top, modifier) {
        Welcome(onBrowse)
        PageHeader(stringResource(CommonR.string.tab_following), Modifier.padding(top = top))
    }
}

@Composable
private fun Welcome(onBrowse: () -> Unit) {
    PageMessage(
        title = stringResource(CommonR.string.following_title),
        text = stringResource(R.string.following_text),
        modifier = Modifier.fillMaxSize().padding(vertical = MESSAGE_CLEARANCE),
    ) {
        val wide = Modifier.width(300.dp)
        val colors = Tokens.color
        // Signing in doesn't exist yet, so these two do nothing.
        PageButton(
            stringResource(R.string.sign_in_with, Platform.TWITCH.label),
            onClick = {},
            modifier = wide.later(Feature.SIGN_IN),
            icon = Platform.TWITCH.logo,
            iconTint = colors.onTwitch,
            container = colors.twitch,
            content = colors.onTwitch,
        )
        PageButton(
            stringResource(R.string.sign_in_with, Platform.KICK.label),
            onClick = {},
            modifier = wide.later(Feature.SIGN_IN),
            icon = Platform.KICK.logo,
            iconTint = colors.onKick,
            container = colors.kick,
            content = colors.onKick,
        )
        PageButton(
            stringResource(CommonR.string.browse_live),
            onClick = onBrowse,
            modifier = wide,
            container = colors.surface,
            content = colors.text,
        )
    }
}
