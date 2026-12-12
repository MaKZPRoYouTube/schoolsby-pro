package by.schoolbypro.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BelarusSchoolCalendarTest {

    @Test
    fun `extracts grade level from class name`() {
        assertEquals(10, BelarusSchoolCalendar.extractGradeLevel("10 «А»"))
        assertEquals(11, BelarusSchoolCalendar.extractGradeLevel("11Б"))
        assertEquals(9, BelarusSchoolCalendar.extractGradeLevel("9 \"В\" класс"))
        assertEquals(2, BelarusSchoolCalendar.extractGradeLevel("2 Г"))
        assertNull(BelarusSchoolCalendar.extractGradeLevel(null))
        assertNull(BelarusSchoolCalendar.extractGradeLevel("Сборная"))
    }

    @Test
    fun `detects 10th grade field camp and early May 25 graduation`() {
        val status10Camp = BelarusSchoolCalendar.getStatus(
            today = LocalDate.of(2026, 5, 28),
            className = "10 «А»"
        )
        assertEquals(BelarusSchoolCalendar.AcademicPhase.FIELD_CAMP_10, status10Camp.phase)
        assertEquals(10, status10Camp.gradeLevel)

        val status10Summer = BelarusSchoolCalendar.getStatus(
            today = LocalDate.of(2026, 6, 6),
            className = "10 «А»"
        )
        assertEquals(BelarusSchoolCalendar.AcademicPhase.SUMMER_HOLIDAYS, status10Summer.phase)

        val status11Exams = BelarusSchoolCalendar.getStatus(
            today = LocalDate.of(2026, 5, 28),
            className = "11 «Б»"
        )
        assertEquals(BelarusSchoolCalendar.AcademicPhase.EXAMS_9_11, status11Exams.phase)

        val status8Quarter4 = BelarusSchoolCalendar.getStatus(
            today = LocalDate.of(2026, 5, 28),
            className = "8 «А»"
        )
        assertEquals(BelarusSchoolCalendar.AcademicPhase.QUARTER, status8Quarter4.phase)
        assertEquals(4, status8Quarter4.quarterNumber)
    }

    @Test
    fun `detects extra winter break for 1st and 2nd grades only`() {
        val status2Grade = BelarusSchoolCalendar.getStatus(
            today = LocalDate.of(2026, 2, 18),
            className = "2 «А»"
        )
        assertEquals(BelarusSchoolCalendar.AcademicPhase.EXTRA_WINTER_BREAK_1_2, status2Grade.phase)

        val status5Grade = BelarusSchoolCalendar.getStatus(
            today = LocalDate.of(2026, 2, 18),
            className = "5 «А»"
        )
        assertEquals(BelarusSchoolCalendar.AcademicPhase.QUARTER, status5Grade.phase)
    }

    @Test
    fun `identifies 10th grade DPY subject`() {
        assertTrue(BelarusSchoolCalendar.is10thGradeDpySubject("Допризывная и медицинская подготовка"))
        assertTrue(BelarusSchoolCalendar.is10thGradeDpySubject("ДПЮ"))
        assertFalse(BelarusSchoolCalendar.is10thGradeDpySubject("Математика"))
    }

    @Test
    fun `restricts weeks strictly within selected quarter boundaries`() {
        // 2026/2027 Q1: 2026-09-01 .. 2026-10-31
        val q1Ref = LocalDate.of(2026, 9, 14)
        assertTrue(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2026, 8, 31), 1, q1Ref))
        assertFalse(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2026, 8, 24), 1, q1Ref))
        assertTrue(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2026, 10, 26), 1, q1Ref))
        assertFalse(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2026, 11, 2), 1, q1Ref))

        // 2026/2027 Q2: 2026-11-09 .. 2026-12-24
        val q2Ref = LocalDate.of(2026, 12, 12)
        assertFalse(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2026, 11, 2), 2, q2Ref))
        assertTrue(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2026, 11, 9), 2, q2Ref))
        assertTrue(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2026, 12, 21), 2, q2Ref))
        assertFalse(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2026, 12, 28), 2, q2Ref))

        // 2026/2027 Q4 upper grades end May 25 vs 8th grade ends May 31
        val q4Ref = LocalDate.of(2027, 4, 15)
        assertTrue(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2027, 5, 24), 4, q4Ref, gradeLevel = 10))
        assertFalse(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2027, 5, 31), 4, q4Ref, gradeLevel = 10))
        assertTrue(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2027, 5, 31), 4, q4Ref, gradeLevel = 8))
    }
}
