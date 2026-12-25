package by.schoolbypro.ui.screens

import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.domain.model.SubjectSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportCardMergeTest {

    @Test
    fun `blank quarter and year marks receive live forecasts`() {
        val rows = buildMergedReportRows(
            termMarks = listOf(
                TermMarkItem(
                    subject = "Mathematics",
                    quarter1 = " ",
                    yearMark = ""
                )
            ),
            currentSummaries = listOf(
                SubjectSummary(
                    subject = "Mathematics",
                    grades = listOf(9),
                    rawMarks = listOf("9"),
                    averageGrade = 9.0,
                    predictedGrade = 9,
                    isAttested = true,
                    marksNeededForAttestation = 0
                )
            ),
            currentQuarterIndex = 0
        )

        assertEquals(1, rows.size)
        assertEquals("9", rows.single().q1)
        assertTrue(rows.single().q1Forecast)
        assertEquals("9", rows.single().year)
        assertTrue(rows.single().yearForecast)
    }

    @Test
    fun `existing term and year marks are preserved`() {
        val rows = buildMergedReportRows(
            termMarks = listOf(
                TermMarkItem(
                    subject = "Mathematics",
                    quarter1 = "8",
                    quarter2 = "",
                    yearMark = "9"
                )
            ),
            currentSummaries = listOf(
                SubjectSummary(
                    subject = "Mathematics",
                    grades = listOf(9),
                    rawMarks = listOf("9"),
                    averageGrade = 9.0,
                    predictedGrade = 10,
                    isAttested = true,
                    marksNeededForAttestation = 0
                )
            ),
            currentQuarterIndex = 1
        )

        assertEquals("8", rows.single().q1)
        assertEquals("10", rows.single().q2)
        assertTrue(rows.single().q2Forecast)
        assertEquals("9", rows.single().year)
        assertFalse(rows.single().yearForecast)
    }
}
