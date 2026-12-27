package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.core.model.Platform

private const val CORNER_SHARE = 0.25f
private const val LOGO_SHARE = 0.62f

/** The small square that says which service a channel is on. It says nothing to a screen reader by itself. */
@Composable
fun PlatformBadge(
    platform: Platform,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
) {
    val colors = Tokens.color
    Box(
        modifier
            .size(size)
            .background(
                if (platform == Platform.TWITCH) colors.twitch else colors.kick,
                RoundedCornerShape(size * CORNER_SHARE),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(platform.logo),
            contentDescription = null,
            modifier = Modifier.size(size * LOGO_SHARE),
            colorFilter = ColorFilter.tint(if (platform == Platform.TWITCH) colors.onTwitch else colors.onKick),
        )
    }
}

/** The service's mark, to be tinted. */
val Platform.logo: Int
    get() =
        when (this) {
            Platform.TWITCH -> R.drawable.ic_twitch
            Platform.KICK -> R.drawable.ic_kick
        }

/** The service's name as it is written. */
val Platform.label: String
    get() =
        when (this) {
            Platform.TWITCH -> "Twitch"
            Platform.KICK -> "Kick"
        }
