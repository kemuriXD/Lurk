package io.github.kemurixd.lurk.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FormatViewersTest {
    @Test
    fun fullCountUsesTheLocaleSeparators() {
        assertEquals("20,052", formatViewerCount(20_052, Locale.US))
        assertEquals("20.052", formatViewerCount(20_052, Locale.GERMANY))
        assertEquals("999", formatViewerCount(999, Locale.US))
        assertEquals("1,234,567", formatViewerCount(1_234_567, Locale.US))
    }
}
