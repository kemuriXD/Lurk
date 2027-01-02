package io.github.kemurixd.lurk.android.common.ui.chat

import io.github.kemurixd.lurk.feature.chat.ChatRow

/** One step on the way from the list that is shown to a new one, to be taken in order. */
internal sealed interface RowChange {
    val at: Int
    val count: Int

    data class Added(
        override val at: Int,
        override val count: Int,
    ) : RowChange

    data class Removed(
        override val at: Int,
        override val count: Int,
    ) : RowChange

    data class Changed(
        override val at: Int,
        override val count: Int,
    ) : RowChange
}

/**
 * What is different in [new], or null when rows have changed places, which chat doesn't do. Goes through both lists
 * once: most of the time a few rows leave at the top and a few come at the bottom.
 */
internal fun changesBetween(
    old: List<ChatRow>,
    new: List<ChatRow>,
): List<RowChange>? {
    val inOld = old.mapTo(HashSet(old.size * 2)) { it.id }
    val inNew = new.mapTo(HashSet(new.size * 2)) { it.id }
    val steps = RowSteps()
    var from = 0
    var to = 0
    while (from < old.size || to < new.size) {
        when {
            from < old.size && old[from].id !in inNew -> {
                steps.removed(to)
                from++
            }

            to < new.size && new[to].id !in inOld -> {
                steps.added(to)
                to++
            }

            from == old.size || to == new.size || old[from].id != new[to].id -> {
                return null
            }

            else -> {
                if (old[from] !== new[to]) steps.changed(to)
                from++
                to++
            }
        }
    }
    return steps.all
}

/** Takes steps of the same kind beside each other as one. */
private class RowSteps {
    val all = ArrayList<RowChange>()

    fun added(at: Int) {
        val last = all.lastOrNull()
        if (last is RowChange.Added && last.at + last.count == at) {
            all[all.lastIndex] = last.copy(count = last.count + 1)
        } else {
            all += RowChange.Added(at, 1)
        }
    }

    fun removed(at: Int) {
        val last = all.lastOrNull()
        if (last is RowChange.Removed && last.at == at) {
            all[all.lastIndex] = last.copy(count = last.count + 1)
        } else {
            all += RowChange.Removed(at, 1)
        }
    }

    fun changed(at: Int) {
        val last = all.lastOrNull()
        if (last is RowChange.Changed && last.at + last.count == at) {
            all[all.lastIndex] = last.copy(count = last.count + 1)
        } else {
            all += RowChange.Changed(at, 1)
        }
    }
}
