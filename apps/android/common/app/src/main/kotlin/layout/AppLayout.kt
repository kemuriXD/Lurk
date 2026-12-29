package io.github.kemurixd.lurk.android.common.app.layout

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import io.github.kemurixd.lurk.feature.browse.RefreshStyle

/** The feature Amazon says to recognise its TVs and sticks by. */
private const val FEATURE_FIRE_TV = "amazon.hardware.fire_tv"

/**
 * Which of its two sets of screens the app shows. A phone or tablet takes a list's new order on a refresh; a TV keeps
 * every channel in its place, because the viewer steps through the list with a remote.
 */
enum class AppLayout(
    val refresh: RefreshStyle,
) {
    PHONE(RefreshStyle.NEW_ORDER),
    TV(RefreshStyle.SAME_PLACES),
}

/** The viewer's own choice if there is one, otherwise what the device says it is. */
fun appLayout(context: Context): AppLayout =
    LayoutChoice(context).saved ?: if (context.isTv()) AppLayout.TV else AppLayout.PHONE

private fun Context.isTv(): Boolean =
    getSystemService(UiModeManager::class.java).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        packageManager.hasSystemFeature(FEATURE_FIRE_TV)
