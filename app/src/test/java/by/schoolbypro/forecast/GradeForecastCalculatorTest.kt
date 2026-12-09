package by.schoolbypro.forecast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradeForecastCalculatorTest {

    @Test
    fun `returns null when there are no grades yet`() {
        assertNull(GradeForecastCalculator.predict(emptyList()))
    }

    @Test
    fun `averages and rounds to the nearest mark`() {
        val forecast = GradeForecastCalculator.predict(listOf(8, 10, 9))
        assertNotNull(forecast)
        assertEquals(9.0, forecast!!.average, 0.001)
        assertEquals(9, forecast.roundedMark)
        assertEquals(3, forecast.gradeCount)
        assertTrue(forecast.isAttested)
        assertEquals(0, forecast.marksNeededForAttestation)
    }

    @Test
    fun `not attested when fewer than 3 marks`() {
        val forecast = GradeForecastCalculator.predict(listOf(9, 8))
        assertNotNull(forecast)
        assertEquals(8.5, forecast!!.average, 0.001)
        assertEquals(9, forecast.roundedMark)
        assertEquals(2, forecast.gradeCount)
        assertFalse(forecast.isAttested)
        assertEquals(1, forecast.marksNeededForAttestation)
    }

    @Test
    fun `clamps into the 1 to 10 range`() {
        val forecast = GradeForecastCalculator.predict(listOf(1, 1))
        assertEquals(1, forecast!!.roundedMark)
    }

    @Test
    fun `calculates how many tens needed to achieve higher mark`() {
        // Current marks: 7, 7 (avg = 7.0). Target = 8 (needs avg >= 7.5).
        // (14 + 10 * k) / (2 + k) >= 7.5 -> 14 + 10k >= 15 + 7.5k -> 2.5k >= 1 -> k = 1
        val advice = GradeForecastCalculator.calculateRequiredMarks(listOf(7, 7), targetMark = 8, gradeToGet = 10)
        assertNotNull(advice)
        assertEquals(8, advice!!.targetMark)
        assertEquals(1, advice.marksCountNeeded)

        // Target = 9 (needs avg >= 8.5)
        // (14 + 10k) / (2 + k) >= 8.5 -> 14 + 10k >= 17 + 8.5k -> 1.5k >= 3 -> k = 2 tens
        val advice9 = GradeForecastCalculator.calculateRequiredMarks(listOf(7, 7), targetMark = 9, gradeToGet = 10)
        assertNotNull(advice9)
        assertEquals(2, advice9!!.marksCountNeeded)
    }

    @Test
    fun `predicts annual mark from quarter marks`() {
        assertNull(GradeForecastCalculator.predictAnnual(emptyList()))

        val partialYear = GradeForecastCalculator.predictAnnual(listOf(8, 9))
        assertNotNull(partialYear)
        assertEquals(8.5, partialYear!!.average, 0.001)
        assertEquals(9, partialYear.predictedYearMark)
        assertEquals(2, partialYear.quartersCount)
        assertFalse(partialYear.isComplete)

        val fullYear = GradeForecastCalculator.predictAnnual(listOf(7, 8, 8, 9))
        assertNotNull(fullYear)
        assertEquals(8.0, fullYear!!.average, 0.001)
        assertEquals(8, fullYear.predictedYearMark)
        assertEquals(4, fullYear.quartersCount)
        assertTrue(fullYear.isComplete)
    }
}
