package io.github.kemurixd.lurk.core.storage

import platform.Foundation.NSUserDefaults

private const val MARKER_KEY = "lurk_installed"

/** Tells the first run after an install from later ones. */
interface InstallMarker {
    fun isFirstRun(): Boolean

    fun markRun()
}

/** Keeps the marker in the user defaults, which the system deletes together with the app. */
class UserDefaultsInstallMarker(
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
) : InstallMarker {
    override fun isFirstRun(): Boolean = !defaults.boolForKey(MARKER_KEY)

    override fun markRun() = defaults.setBool(true, forKey = MARKER_KEY)
}
