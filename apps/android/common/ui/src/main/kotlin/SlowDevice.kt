package io.github.kemurixd.lurk.android.common.ui

import android.app.ActivityManager
import android.content.Context

/** The feature Amazon says to recognise its TVs and sticks by. */
private const val FEATURE_FIRE_TV = "amazon.hardware.fire_tv"

/** With less memory than this, a device counts as slow. */
private const val LEAST_BYTES = 3L * 1024 * 1024 * 1024 / 2

/** Whether this device would only stutter through a movement, so that it had better be left standing still. */
internal fun isSlowDevice(context: Context): Boolean {
    val activities = context.getSystemService(ActivityManager::class.java)
    val memory = ActivityManager.MemoryInfo().also(activities::getMemoryInfo)
    return context.packageManager.hasSystemFeature(FEATURE_FIRE_TV) ||
        activities.isLowRamDevice ||
        memory.totalMem < LEAST_BYTES
}
