package io.github.kemurixd.lurk.android.common.ui.chat

import android.view.View
import android.view.ViewGroup

/** Shows what it is given a moment later, because that is made on another thread. */
internal interface Waiting {
    /** What isn't on screen yet, in words for whoever waits for it. Null once all of it is. */
    val waitsFor: String?
}

/** What chat in [view] has been given and doesn't show yet. Null once it shows everything. */
fun chatWaitsFor(view: View): String? =
    (view as? Waiting)?.waitsFor
        ?: (view as? ViewGroup)?.let { all ->
            (0 until all.childCount).firstNotNullOfOrNull { chatWaitsFor(all.getChildAt(it)) }
        }
