package by.schoolbypro.ui.components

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
    fun newYearArrivedSwitchesOnJanFirst() {
        assertFalse(isNewYearArrived(LocalDate.of(2026, 12, 31)))
        assertTrue(isNewYearArrived(LocalDate.of(2027, 1, 1)))
        assertTrue(isNewYearArrived(LocalDate.of(2027, 1, 10)))
        assertFalse(isNewYearArrived(LocalDate.of(2027, 1, 11)))
    }
}
