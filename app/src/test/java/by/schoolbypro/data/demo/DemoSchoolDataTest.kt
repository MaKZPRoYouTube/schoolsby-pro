package by.schoolbypro.data.demo

import by.schoolbypro.domain.BelarusSchoolCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DemoSchoolDataTest {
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
                    }
                }
            }
        }
    }
}
