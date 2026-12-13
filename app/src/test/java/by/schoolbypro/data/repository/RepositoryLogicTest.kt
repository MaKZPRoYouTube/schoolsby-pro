package by.schoolbypro.data.repository

import by.schoolbypro.domain.model.NewMarkKeyBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryLogicTest {

    @Test
    fun `NewMarkKeyBuilder extracts lesson index consistently with repository and HomeViewModel`() {
        val dayId = "101_93_2026-10-05_1"
        val entityId = "${dayId}_4_2_Ист._Бел"
        val extractedIndex = NewMarkKeyBuilder.extractLessonIndex(
            entityId = entityId,
            dayId = dayId,
            lessonNumber = 4
        )
        assertEquals(2, extractedIndex)

        val repoKey = NewMarkKeyBuilder.forLesson(dayId, extractedIndex, 4, "Ист._Бел", "9/10")
        val homeKey = NewMarkKeyBuilder.forLesson(dayId, 2, 4, "Ист._Бел", "9/10")
        assertEquals(repoKey, homeKey)
    }

    @Test
    fun `NewMarkKeyBuilder handles null lesson number`() {
        val dayId = "101_93_2026-10-05_0"
        val entityId = "${dayId}_null_5_Математика"
        assertEquals(
            5,
            NewMarkKeyBuilder.extractLessonIndex(entityId = entityId, dayId = dayId, lessonNumber = null)
        )
    }

    @Test
    fun `weekBelongsToQuarter avoids false substring matches`() {
        assertTrue(SchoolsByRepositoryImpl.weekBelongsToQuarter("1000001_93_2026-10-05", "93"))
        assertTrue(SchoolsByRepositoryImpl.weekBelongsToQuarter("1000001_93", "93"))
        assertFalse(SchoolsByRepositoryImpl.weekBelongsToQuarter("1000001_93_2026-10-05", "9"))
        assertFalse(SchoolsByRepositoryImpl.weekBelongsToQuarter("1000001_93", "9"))
        assertTrue(SchoolsByRepositoryImpl.weekBelongsToQuarter(null, "9"))
    }

    @Test
    fun `parseStoredHomeworkLinks preserves commas in URLs and supports legacy comma format`() {
        val newlineStored = listOf(
            "https://example.com/a,b/file.pdf",
            "/attachment/123,456"
        ).joinToString("\n")
        assertEquals(
            listOf("https://example.com/a,b/file.pdf", "/attachment/123,456"),
            SchoolsByRepositoryImpl.parseStoredHomeworkLinks(newlineStored)
        )

        val legacyStored = "https://schools.by/a,/attachment/2"
        assertEquals(
            listOf("https://schools.by/a", "/attachment/2"),
            SchoolsByRepositoryImpl.parseStoredHomeworkLinks(legacyStored)
        )
    }
}
