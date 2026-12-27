package by.schoolbypro.ui.viewmodel

import by.schoolbypro.data.demo.DemoSchoolData
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.domain.BelarusSchoolCalendar
import by.schoolbypro.domain.model.DayWithLessons
import by.schoolbypro.ui.NavigationTab
import by.schoolbypro.ui.resolveNavigationTabForAction
import by.schoolbypro.worker.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        // Subject-equal weighting: (10 + 8 + 8) / 3, matching the headline average.
        assertEquals(26.0 / 3.0, points[0].average, 0.001)
        assertEquals("9", points[1].lastMark)
        assertEquals(5, points[1].marksCount)
        assertEquals(8.75, points[1].average, 0.001)
    }

    @Test
    fun `last trend point equals headline overall average when subject lesson counts differ`() {
        // Математика: много низких отметок, Физика: одна высокая. Среднее по всем
        // отметкам скопом и среднее из средних по предметам заметно расходятся —
        // график и заголовок обязаны показывать одно и то же число.
        val day1 = DayWithLessons(
            dayId = "d1",
            label = "Понедельник, 07.12",
            dateIso = "2026-12-07",
            lessons = listOf(
                Lesson(1, "Математика", null, emptyList(), false, 4, "4", false),
                Lesson(2, "Математика", null, emptyList(), false, 4, "4", false),
                Lesson(3, "Математика", null, emptyList(), false, 5, "5", false),
                Lesson(4, "Физика", null, emptyList(), false, 10, "10", false)
            )
        )
        val day2 = DayWithLessons(
            dayId = "d2",
            label = "Вторник, 08.12",
            dateIso = "2026-12-08",
            lessons = listOf(
                Lesson(1, "Математика", null, emptyList(), false, 4, "4", false),
                Lesson(2, "Физика", null, emptyList(), false, 9, "9", false)
            )
        )
        val days = listOf(day1, day2)

        val points = buildQuarterGpaTrend(days)
        val headline = overallAverageOf(computeLiveSubjectSummaries(days))

        // Математика: (4+4+5+4)/4 = 4.25; Физика: (10+9)/2 = 9.5; среднее = 6.875
        assertEquals(6.875, headline, 0.001)
        assertEquals(headline, points.last().average, 0.001)
    }

    @Test
    fun `non graded class hours do not distort the trend or add a chart point`() {
        val days = listOf(
            DayWithLessons("d1", null, listOf(
                Lesson(1, "Физика", null, emptyList(), false, 8, "8", false),
                Lesson(2, "Кл. час", null, emptyList(), false, 10, "10", false)
            ), "2026-12-07"),
            DayWithLessons("d2", null, listOf(
                Lesson(1, "Класны час", null, emptyList(), false, 9, "9", false)
            ), "2026-12-08")
        )
        val points = buildQuarterGpaTrend(days)
        assertEquals(1, points.size)
        assertEquals(1, points.single().marksCount)
        assertEquals("8", points.single().lastMark)
        assertEquals(overallAverageOf(computeLiveSubjectSummaries(days)), points.single().average, 0.001)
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

    @Test
    fun `deduplicateDaysByDate keeps richer lesson snapshot for duplicate dates`() {
        val sparse = DayWithLessons(
            dayId = "q2_2026-12-07_a",
            label = "Понедельник, 07.12",
            dateIso = "2026-12-07",
            lessons = listOf(Lesson(1, "Математика", null, emptyList(), false, null, null, false))
        )
        val populated = DayWithLessons(
            dayId = "q2_2026-12-07_b",
            label = "Понедельник, 07.12",
            dateIso = "2026-12-07",
            lessons = listOf(
                Lesson(1, "Математика", null, emptyList(), false, 10, "10", false),
                Lesson(2, "Физика", null, emptyList(), false, 9, "9", false)
            )
        )

        val deduped = dedupeDaysByDate(listOf(sparse, populated))
        assertEquals(1, deduped.size)
        assertEquals("q2_2026-12-07_b", deduped.first().first.dayId)
    }

    @Test
    fun `calendar week overlap and notification deep link routing work accurately`() {
        val refDate = LocalDate.of(2026, 12, 10)
        assertTrue(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2026, 11, 9), 2, refDate))
        assertFalse(BelarusSchoolCalendar.doesWeekOverlapQuarter(LocalDate.of(2026, 11, 2), 2, refDate))

        assertEquals(
            NavigationTab.DIARY,
            resolveNavigationTabForAction(NotificationHelper.ACTION_OPEN_DIARY, null)
        )
        assertEquals(
            NavigationTab.DIARY,
            resolveNavigationTabForAction(null, NotificationHelper.TARGET_TAB_DIARY)
        )
        assertNull(resolveNavigationTabForAction("android.intent.action.MAIN", null))
    }
}
