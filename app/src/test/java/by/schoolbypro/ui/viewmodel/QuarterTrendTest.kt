package by.schoolbypro.ui.viewmodel

import by.schoolbypro.data.demo.DemoSchoolData
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.domain.model.DayWithLessons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuarterTrendTest {

    @Test
    fun `includes all marks received across multiple lessons on the same date`() {
        val day1 = DayWithLessons(
            dayId = "2_2026-12-07_0",
            label = "Понедельник, 07.12",
            dateIso = "2026-12-07",
            lessons = listOf(
                Lesson(1, "Математика", null, emptyList(), false, 10, "10", false),
                Lesson(2, "Физика", null, emptyList(), false, 9, "9/7", false),
                Lesson(3, "История", null, emptyList(), false, null, "н", false),
                Lesson(4, "Химия", null, emptyList(), false, 8, "8", false)
            )
        )
        val day2 = DayWithLessons(
            dayId = "2_2026-12-07_1",
            label = "Вторник, 08.12",
            dateIso = "2026-12-08",
            lessons = listOf(
                Lesson(1, "Литература", null, emptyList(), false, 9, "9", false)
            )
        )

        val points = buildQuarterGpaTrend(listOf(day1, day2))
        assertEquals(2, points.size)
        assertEquals("07.12", points[0].dateLabel)
        assertEquals("10, 9/7, 8", points[0].lastMark)
        assertEquals(4, points[0].marksCount)
        assertEquals(8.5, points[0].average, 0.001)
        assertEquals("9", points[1].lastMark)
        assertEquals(5, points[1].marksCount)
    }

    @Test
    fun `computeLiveSubjectSummaries updates GPA dynamically as quarter weeks arrive`() {
        val fixedDate = LocalDate.of(2026, 12, 10)
        val demoWeeks = DemoSchoolData.getWeeksForQuarter("demo_q2", today = fixedDate)
        assertEquals(4, demoWeeks.size)

        fun toDays(weekCount: Int): List<DayWithLessons> =
            demoWeeks.take(weekCount).flatMapIndexed { wIdx, week ->
                week.days.mapIndexed { dIdx, day ->
                    DayWithLessons(
                        dayId = "demo_w${wIdx}_d${dIdx}",
                        label = day.label,
                        dateIso = day.dateIso,
                        lessons = day.lessons
                    )
                }
            }

        val summariesWeek1 = computeLiveSubjectSummaries(toDays(1))
        val summariesWeeks1To2 = computeLiveSubjectSummaries(toDays(2))
        val summariesAll4Weeks = computeLiveSubjectSummaries(toDays(4))

        val grades1 = summariesWeek1.flatMap { it.grades }
        val grades2 = summariesWeeks1To2.flatMap { it.grades }
        val grades4 = summariesAll4Weeks.flatMap { it.grades }

        assertTrue(grades1.isNotEmpty())
        assertTrue(grades2.size > grades1.size)
        assertTrue(grades4.size > grades2.size)

        val gpa1 = grades1.average()
        val gpa2 = grades2.average()
        val gpa4 = grades4.average()

        assertTrue("Expected GPA after week 2 ($gpa2) > week 1 ($gpa1)", gpa2 > gpa1)
        assertTrue("Expected GPA after 4 weeks ($gpa4) > week 2 ($gpa2)", gpa4 > gpa2)
    }

    @Test
    fun `demo data exposes quarters, term marks, and school news`() {
        val fixedDate = LocalDate.of(2026, 12, 10)
        val quarters = DemoSchoolData.quarters(fixedDate)
        assertEquals(4, quarters.size)
        assertEquals(1, quarters.count { it.isCurrent })
        assertTrue(DemoSchoolData.getTermMarks().isNotEmpty())
        assertTrue(DemoSchoolData.getNews().isNotEmpty())
    }
}
