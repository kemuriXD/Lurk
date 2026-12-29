package io.github.kemurixd.lurk.feature.common

import kotlin.test.Test
import kotlin.test.assertEquals

class TvBackTest {
    private val flags = listOf(false, true)

    @Test
    fun anOpenLayerClosesFirst() {
        flags.forEach { watching ->
            flags.forEach { onFirstRow ->
                flags.forEach { onRail ->
                    assertEquals(TvBackStep.CLOSE_LAYER, tvBack(true, watching, onFirstRow, onRail))
                }
            }
        }
    }

    @Test
    fun thenTheStreamIsLeft() {
        flags.forEach { onFirstRow ->
            flags.forEach { onRail ->
                assertEquals(TvBackStep.LEAVE_STREAM, tvBack(false, true, onFirstRow, onRail))
            }
        }
    }

    @Test
    fun aLowerRowGoesBackToTheFirst() {
        assertEquals(TvBackStep.FIRST_ROW, tvBack(false, false, onFirstRow = false, onRail = false))
    }

    @Test
    fun theFirstRowGoesToTheRail() {
        assertEquals(TvBackStep.TO_RAIL, tvBack(false, false, onFirstRow = true, onRail = false))
    }

    @Test
    fun onlyTheRailExits() {
        assertEquals(TvBackStep.EXIT, tvBack(false, false, onFirstRow = true, onRail = true))
        assertEquals(TvBackStep.EXIT, tvBack(false, false, onFirstRow = false, onRail = true))
    }
}
