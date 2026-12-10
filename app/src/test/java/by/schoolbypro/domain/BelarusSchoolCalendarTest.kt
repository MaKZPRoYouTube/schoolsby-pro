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
}
