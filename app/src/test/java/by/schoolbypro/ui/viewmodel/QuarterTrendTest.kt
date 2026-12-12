package by.schoolbypro.ui.viewmodel

import by.schoolbypro.data.model.Lesson
import by.schoolbypro.domain.model.DayWithLessons
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
