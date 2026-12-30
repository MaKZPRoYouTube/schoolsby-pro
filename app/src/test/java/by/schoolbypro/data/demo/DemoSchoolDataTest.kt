package by.schoolbypro.data.demo

import by.schoolbypro.domain.BelarusSchoolCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DemoSchoolDataTest {
    @Test
    fun `a Monday preview keeps homework and tests but grades and absences wait until the lesson day`() {
        val monday = LocalDate.of(2026, 11, 9)
        val week = DemoSchoolData.getWeekForDate("demo_q2", monday, monday)
        val updated = DemoSchoolData.getWeekForDate("demo_q2", monday, monday.plusDays(1))
        assertEquals(listOf(8, 7, 8, 9, 7), week.days.first().lessons.flatMap { it.numericGrades })
        assertEquals(0, week.missedLessons)
        assertEquals(1, updated.missedLessons)
        assertEquals(updated.days[1].copy(lessons = updated.days[1].lessons.map { it.copy(grade = null, mark = null) }), week.days[1])
        assertTrue(week.days[1].lessons.any { it.looksLikeUpcomingTest && !it.homework.isNullOrBlank() })
        assertEquals(listOf(8, 7), updated.days[1].lessons.flatMap { it.numericGrades })
        assertTrue(updated.days.drop(2).flatMap { it.lessons }.all { it.mark == null && it.grade == null })
    }

    @Test
    fun `first quarter results are forecasts until the end of the quarter`() {
        for (end in listOf(LocalDate.of(2025, 11, 1), LocalDate.of(2026, 10, 31))) {
            val results = DemoSchoolData.getTermMarks(end)
            assertTrue(results.isNotEmpty() && results.all { it.quarter1 != null })
            assertEquals(results.map { it.copy(quarter1 = null) }, DemoSchoolData.getTermMarks(end.minusDays(1)))
            assertEquals(results, DemoSchoolData.getTermMarks(end.plusDays(1)))
        }
    }

    @Test
    fun `weekend homework belongs to next Monday and never crosses into a break`() {
        val monday = LocalDate.of(2026, 12, 21)
        val actual = DemoSchoolData.getWeeksForQuarter("demo_q2", monday).first().days.first()
        for (daysBefore in 1L..3L) {
            val preview = requireNotNull(DemoSchoolData.nextMondayHomework(monday.minusDays(daysBefore)))
            assertEquals("demo_q2_2026-12-21_0", preview.dayId)
            assertEquals(actual.dateIso, preview.dateIso)
            assertEquals(actual.lessons.map { it.copy(grade = null, mark = null) }, preview.lessons)
        }
        for (date in listOf("2026-12-17", "2026-10-30", "2026-12-26", "2027-01-10", "2027-05-28")) {
            assertEquals(date, null, DemoSchoolData.nextMondayHomework(LocalDate.parse(date)))
        }
    }

    @Test
    fun `holidays show the latest completed quarter until school resumes`() {
        val cases = mapOf(
            "2026-11-01" to 1, "2026-11-09" to 2,
            "2026-12-27" to 2, "2027-01-10" to 2, "2027-01-11" to 3,
            "2027-03-23" to 3, "2027-03-29" to 4,
            "2027-06-10" to 4, "2027-08-31" to 4, "2027-09-01" to 1
        )
        for ((date, quarter) in cases) {
            val today = LocalDate.parse(date)
            val active = DemoSchoolData.quarters(today).single { it.isCurrent }
            assertEquals(date, "demo_q$quarter", active.id)
            val week = DemoSchoolData.getWeeksForQuarter(active.id, today).first()
            assertTrue(date, !requireNotNull(week.weekDate).isAfter(today))
        }
    }

    @Test
    fun `all demo weeks have lessons within their quarter and reversible paging`() {
        for (date in listOf("2026-09-01", "2026-12-27", "2027-01-11", "2027-05-25", "2027-07-14")) {
            val today = LocalDate.parse(date)
            for (quarter in 1..4) {
                val range = requireNotNull(BelarusSchoolCalendar.getQuarterDateRange(quarter, today, 10))
                val weeks = DemoSchoolData.getWeeksForQuarter("demo_q$quarter", today)
                assertTrue(weeks.size in 1..4)
                weeks.forEachIndexed { i, week ->
                    assertEquals(weeks.getOrNull(i + 1)?.weekDate, week.prevWeekDate)
                    assertEquals(weeks.getOrNull(i - 1)?.weekDate, week.nextWeekDate)
                    assertTrue(week.days.isNotEmpty())
                    for (day in week.days) {
                        assertTrue("${day.dateIso} outside $range", LocalDate.parse(day.dateIso) in range)
                        if (LocalDate.parse(day.dateIso) > today) {
                            assertTrue(day.lessons.all { it.grade == null && it.mark == null })
                        }
                    }
                    assertEquals(week.days.sumOf { day -> day.lessons.count { it.isAbsent } }, week.missedLessons)
                }
            }
        }
    }
}
