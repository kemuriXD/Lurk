package io.github.kemurixd.lurk.android.common.app.layout

import android.content.Context

private const val FILE = "layout"
private const val CHOICE = "choice"

/**
 * The layout the viewer chose over what the device reports, for TV boxes that call themselves tablets.
 *
 * It has a small file of its own rather than a place in the app's settings: those load in the background, and this is
 * needed before the core starts and the first frame is drawn.
 */
internal class LayoutChoice(
    context: Context,
) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Null when the viewer has not chosen, and for a name this version doesn't know. */
    val saved: AppLayout?
        get() = prefs.getString(CHOICE, null)?.let { name -> AppLayout.entries.find { it.name == name } }

    /** Keeps [choice], or forgets the last one for null. It is on disk when this returns true. */
    fun save(choice: AppLayout?): Boolean {
        val edit = prefs.edit()
        if (choice == null) edit.remove(CHOICE) else edit.putString(CHOICE, choice.name)
        return edit.commit()
    }
}
