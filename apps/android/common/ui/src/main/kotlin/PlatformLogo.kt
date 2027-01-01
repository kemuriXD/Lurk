package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.core.model.Platform

private const val HALF_BRIGHT = 0.5f

/**
 * The logo that says which service a channel is on, [size] high and in the colour for what it stands [on]. It says
 * nothing to a screen reader by itself.
 */
@Composable
fun PlatformLogo(
    platform: Platform,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    on: Color = Tokens.color.background,
) {
    Image(
        painter = painterResource(platform.logo),
        contentDescription = null,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(platform.logoColor(on)),
    )
}

/** The colour in which the logo can be seen [on] this, whatever the theme: a white button is light in the dark one. */
fun Platform.logoColor(on: Color): Color {
    val colors = if (on.luminance() > HALF_BRIGHT) Tokens.light else Tokens.dark
    return when (this) {
        Platform.TWITCH -> colors.twitchLogo
        Platform.KICK -> colors.kickLogo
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
