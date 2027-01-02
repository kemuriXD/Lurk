package io.github.kemurixd.lurk.android.common.ui.chat

import io.github.kemurixd.lurk.feature.chat.ChatRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class RowChangeTest {
    private val ten = List(10) { message(it) }

    @Test
    fun `new ones at the bottom and old ones gone from the top`() =
        assertEquals(
            listOf(RowChange.Removed(0, 2), RowChange.Added(8, 3)),
            changesBetween(ten, ten.drop(2) + List(3) { message(10 + it) }),
        )

    @Test
    fun `a row with the same ID that is another object has changed`() =
        assertEquals(
            listOf(RowChange.Changed(3, 2)),
            changesBetween(ten, ten.map { if (it.id in listOf("3", "4")) it.copy(deleted = true) else it }),
        )

    @Test
    fun `nothing to do for the same rows`() = assertEquals(emptyList<RowChange>(), changesBetween(ten, ten.toList()))

    @Test
    fun `rows that trade places are not put into steps`() = assertNull(changesBetween(ten, ten.reversed()))

    @Test
    fun `the steps always lead from one to the other`() {
        val random = Random(7)
        repeat(300) {
            val all = List(40) { id -> message(id) }
            val old = all.filter { random.nextInt(3) > 0 }
            val new = all.filter { random.nextInt(3) > 0 }.map { if (random.nextInt(4) == 0) it.copy() else it }

            val steps = checkNotNull(changesBetween(old, new))

            val ids = old.map(ChatRow::id).toMutableList()
            steps.forEach { step ->
                when (step) {
                    is RowChange.Added -> {
                        ids.addAll(
                            step.at,
                            new.subList(step.at, step.at + step.count).map(ChatRow::id),
                        )
                    }

                    is RowChange.Removed -> {
                        repeat(step.count) { ids.removeAt(step.at) }
                    }

                    is RowChange.Changed -> {
                        assertEquals(ids[step.at], new[step.at].id)
                    }
                }
            }
            assertEquals(new.map(ChatRow::id), ids)
        }
    }
}
