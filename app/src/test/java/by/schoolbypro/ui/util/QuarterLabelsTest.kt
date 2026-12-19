package by.schoolbypro.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuarterLabelsTest {

    @Test
    fun `parses bare quarter numbers`() {
        assertEquals(1, parseQuarterNumber("1", 0))
        assertEquals(4, parseQuarterNumber("4", 3))
        assertEquals(2, parseQuarterNumber(" 2 ", 0))
    }

    @Test
    fun `parses legacy localized labels from every supported language`() {
        assertEquals(1, parseQuarterNumber("1 четверть", 0))
        assertEquals(2, parseQuarterNumber("2 ЧВЭРЦЬ", 0))
        assertEquals(1, parseQuarterNumber("1 ЧЕТВЕРТЬ", 0))
        assertEquals(3, parseQuarterNumber("Quarter 3", 0))
        assertEquals(4, parseQuarterNumber("QUARTER 4", 0))
    }

    @Test
    fun `blank labels fall back to the position`() {
        assertEquals(1, parseQuarterNumber("", 0))
        assertEquals(3, parseQuarterNumber("   ", 2))
    }

    @Test
    fun `unknown labels are preserved by the caller`() {
        assertNull(parseQuarterNumber("I", 0))
        assertNull(parseQuarterNumber("semester 1", 0))
    }
}
