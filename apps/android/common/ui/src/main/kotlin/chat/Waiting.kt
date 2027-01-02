package io.github.kemurixd.lurk.android.common.ui.chat

import android.view.View
import android.view.ViewGroup
import java.util.concurrent.atomic.AtomicInteger

/** Shows what it is given a moment later, because that is made on another thread. */
internal interface Waiting {
    /** What isn't on screen yet, in words for whoever waits for it. Null once all of it is. */
    val waitsFor: String?
}

private val working = AtomicInteger()

/** Lays out lines. A list that is taken away meanwhile no longer waits for that, yet it goes on until it is done. */
internal fun <T> layingOut(work: () -> T): T {
    working.incrementAndGet()
    return try {
        work()
    } finally {
        working.decrementAndGet()
    }
}

/** Whether lines are laid out anywhere, also for lists that are gone. */
val isChatLaidOut: Boolean get() = working.get() == 0

/** What chat in [view] has been given and doesn't show yet. Null once it shows everything. */
fun chatWaitsFor(view: View): String? =
    (view as? Waiting)?.waitsFor
        ?: (view as? ViewGroup)?.let { all ->
            (0 until all.childCount).firstNotNullOfOrNull { chatWaitsFor(all.getChildAt(it)) }
        }
