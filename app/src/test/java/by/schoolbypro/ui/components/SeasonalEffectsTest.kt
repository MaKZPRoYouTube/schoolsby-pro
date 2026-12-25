package by.schoolbypro.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SeasonalEffectsTest {
    @Test
    fun newYearSeasonWindowIsAccurate() {
        assertFalse(isNewYearSeason(LocalDate.of(2026, 12, 19)))
        assertTrue(isNewYearSeason(LocalDate.of(2026, 12, 20)))
        assertTrue(isNewYearSeason(LocalDate.of(2026, 12, 25)))
        assertTrue(isNewYearSeason(LocalDate.of(2026, 12, 31)))
        assertTrue(isNewYearSeason(LocalDate.of(2027, 1, 1)))
        assertTrue(isNewYearSeason(LocalDate.of(2027, 1, 10)))
        assertFalse(isNewYearSeason(LocalDate.of(2027, 1, 11)))
        assertFalse(isNewYearSeason(LocalDate.of(2027, 6, 15)))
    }

    @Test
    fun daysUntilNextNewYearCountsDownToJanuaryFirst() {
        assertEquals(12, daysUntilNextNewYear(LocalDate.of(2026, 12, 20)))
        assertEquals(7, daysUntilNextNewYear(LocalDate.of(2026, 12, 25)))
        assertEquals(1, daysUntilNextNewYear(LocalDate.of(2026, 12, 31)))
        assertEquals(0, daysUntilNextNewYear(LocalDate.of(2027, 1, 1)))
        // 2027 is not a leap year: Jan 2, 2027 -> Jan 1, 2028 is 364 days.
        assertEquals(364, daysUntilNextNewYear(LocalDate.of(2027, 1, 2)))
        // Leap-year span: Jan 2, 2028 -> Jan 1, 2029 includes Feb 29, 2028.
        assertEquals(365, daysUntilNextNewYear(LocalDate.of(2028, 1, 2)))
    }

    @Test
    fun winterBreakMatchesBelarusCalendar() {
        // 2026/2027 schedule: winter break Dec 25, 2026 – Jan 10, 2027.
        assertFalse(isWinterSchoolBreak(LocalDate.of(2026, 12, 24)))
        assertTrue(isWinterSchoolBreak(LocalDate.of(2026, 12, 25)))
        assertTrue(isWinterSchoolBreak(LocalDate.of(2027, 1, 1)))
        assertTrue(isWinterSchoolBreak(LocalDate.of(2027, 1, 10)))
        assertFalse(isWinterSchoolBreak(LocalDate.of(2027, 1, 11)))
        assertFalse(isWinterSchoolBreak(LocalDate.of(2026, 6, 15)))
    }

    @Test
    fun newYearArrivedSwitchesOnJanFirst() {
        assertFalse(isNewYearArrived(LocalDate.of(2026, 12, 31)))
        assertTrue(isNewYearArrived(LocalDate.of(2027, 1, 1)))
        assertTrue(isNewYearArrived(LocalDate.of(2027, 1, 10)))
        assertFalse(isNewYearArrived(LocalDate.of(2027, 1, 11)))
    }
}
