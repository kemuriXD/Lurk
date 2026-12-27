package io.github.kemurixd.lurk.android.common.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalColors = staticCompositionLocalOf { Tokens.dark }

private val DarkScheme =
    Tokens.dark.run {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            background = background,
            onBackground = text,
            surface = background,
            onSurface = text,
            onSurfaceVariant = textQuiet,
            surfaceContainerLow = surface,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHigh,
            scrim = dim,
        )
    }

private val LightScheme =
    Tokens.light.run {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            background = background,
            onBackground = text,
            surface = background,
            onSurface = text,
            onSurfaceVariant = textQuiet,
            surfaceContainerLow = surface,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHigh,
            scrim = dim,
        )
    }

/**
 * Lurk's colours, dark unless [light] is set, whatever the device is on. Screens read [Tokens]. Material gets the same
 * colours, so that the few parts taken from it fit in.
 */
@Composable
fun LurkTheme(
    light: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalColors provides if (light) Tokens.light else Tokens.dark) {
        MaterialTheme(colorScheme = if (light) LightScheme else DarkScheme, content = content)
    }
}
