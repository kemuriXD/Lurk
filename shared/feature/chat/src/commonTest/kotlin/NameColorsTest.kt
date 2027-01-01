package io.github.kemurixd.lurk.feature.chat

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class NameColorsTest {
    private fun rgb(hex: String) = (0xFF000000 or hex.removePrefix("#").toLong(16)).toInt()

    @Test
    fun aReadableColorStaysAsItIs() {
        assertEquals(rgb("#DEB2FF"), NameColors.of("#DEB2FF", "user_a").onDark)
        assertEquals(rgb("#8B0000"), NameColors.of("#8B0000", "user_a").onLight)
    }

    @Test
    fun everyColorCanBeReadOnBothThemes() {
        val steps = listOf("00", "33", "66", "99", "CC", "FF")
        for (r in steps) {
            for (g in steps) {
                for (b in steps) {
                    val color = NameColors.of("#$r$g$b", "user_a")
                    val dark = NameColors.contrast(color.onDark, NameColors.DARK_GROUND)
                    val light = NameColors.contrast(color.onLight, NameColors.LIGHT_GROUND)
                    assertTrue(dark >= NameColors.CONTRAST, "#$r$g$b on dark is $dark")
                    assertTrue(light >= NameColors.CONTRAST, "#$r$g$b on light is $light")
                }
            }
        }
    }

    @Test
    fun aCorrectedColorKeepsItsHue() {
        // Plain blue is unreadable on dark. It has to become a lighter blue, not grey and not another colour.
        val color = NameColors.of("#0000FF", "user_a").onDark
        val (r, g, b) = listOf(16, 8, 0).map { color shr it and 0xFF }
        assertEquals(0xFF, b)
        assertTrue(abs(r - g) <= 1 && r < b, "$r $g $b")
    }

    @Test
    fun noMoreIsChangedThanNeeded() {
        val color = NameColors.of("#0000FF", "user_a").onDark
        assertTrue(NameColors.contrast(color, NameColors.DARK_GROUND) < NameColors.CONTRAST + 0.2)
    }

    @Test
    fun whoeverPickedNoneAlwaysGetsTheSame() {
        for (none in listOf(null, "", "red", "#12", "#GGGGGG")) {
            assertEquals(NameColors.of(null, "user_a"), NameColors.of(none, "user_a"))
        }
        assertNotEquals(NameColors.of(null, "user_a"), NameColors.of(null, "user_b"))
        assertTrue((0..40).map { NameColors.of(null, "user_$it") }.toSet().size > 8)
    }

    @Test
    fun contrastIsTheUsualMeasure() {
        assertEquals(21.0, NameColors.contrast(rgb("#FFFFFF"), rgb("#000000")), 0.01)
        assertEquals(4.48, NameColors.contrast(rgb("#777777"), rgb("#FFFFFF")), 0.01)
    }
}
