package io.github.kemurixd.lurk.android.phone.watch

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.provider.Settings
import android.view.OrientationEventListener
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

/** Which way up a screen or a hand has the phone. */
internal enum class Way { UPRIGHT, SIDEWAYS }

/** Below this many dp at its narrowest it is a phone, as Android draws the line as well. */
private const val TABLET = 600

/**
 * The orientation to ask of the system. Only a stream turns on a phone; the lists stay upright. [asked] is what the
 * viewer asked for with the button on the picture. Tablets and anything without a way up of its own turn as they like.
 */
internal fun orientationFor(
    watching: Boolean,
    asked: Way?,
    isPhone: Boolean,
): Int =
    when {
        watching && asked == Way.SIDEWAYS -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        watching && asked == Way.UPRIGHT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        watching || !isPhone -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

private const val QUARTER = 90
private const val HALF = 180

/** How far from straight the phone may be held and still count as held that way. */
private const val LEAN = 25

/** How the phone is held at [degrees] from upright, or null when it is somewhere in between or lies flat. */
internal fun heldAt(degrees: Int): Way? {
    if (degrees == OrientationEventListener.ORIENTATION_UNKNOWN) return null
    val off = degrees % HALF
    return when {
        off <= LEAN || off >= HALF - LEAN -> Way.UPRIGHT
        off in QUARTER - LEAN..QUARTER + LEAN -> Way.SIDEWAYS
        else -> null
    }
}

/** Turns the picture for the button on it. */
@Stable
internal class Turning(
    asked: MutableState<Way?>,
) {
    var asked by asked
        internal set

    fun to(way: Way) {
        asked = way
    }
}

/** Neither a tablet nor a TV. */
@Composable
internal fun isPhone(): Boolean {
    val configuration = LocalConfiguration.current
    val isTv = configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION
    return configuration.smallestScreenWidthDp < TABLET && !isTv
}

/**
 * Keeps the lists upright and lets the picture turn. A turn asked for with the button stays until the phone is really
 * held that way; from then on it turns by itself again. Where the viewer has turned off turning in the system it stays
 * until the button is pressed again.
 */
@Composable
internal fun rememberTurning(watching: Boolean): Turning {
    val asked = rememberSaveable { mutableStateOf<Way?>(null) }
    val turning = remember(asked) { Turning(asked) }
    val activity = LocalActivity.current
    val wanted = orientationFor(watching, turning.asked, isPhone())
    DisposableEffect(activity, wanted) {
        activity?.requestedOrientation = wanted
        onDispose { }
    }
    DisposableEffect(watching) {
        onDispose { if (watching && activity?.isChangingConfigurations != true) turning.asked = null }
    }
    turning.asked?.let { way -> UntilHeld(way) { turning.asked = null } }
    return turning
}

@Composable
private fun UntilHeld(
    way: Way,
    onHold: () -> Unit,
) {
    val context = LocalContext.current
    val hold by rememberUpdatedState(onHold)
    DisposableEffect(context, way) {
        val listener =
            object : OrientationEventListener(context) {
                override fun onOrientationChanged(orientation: Int) {
                    if (heldAt(orientation) != way) return
                    val turns =
                        Settings.System.getInt(
                            context.contentResolver,
                            Settings.System.ACCELEROMETER_ROTATION,
                            0,
                        )
                    if (turns != 0) hold()
                }
            }
        listener.enable()
        onDispose { listener.disable() }
    }
}
