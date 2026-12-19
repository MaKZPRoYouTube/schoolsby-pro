package by.schoolbypro.forecast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradeForecastCalculatorTest {
    @Test
    fun `invalid grades do not change the average or attestation`() {
        assertNull(GradeForecastCalculator.predict(listOf(0, -7, 90)))
        val result = GradeForecastCalculator.predictFromMarkStrings(listOf("-9", "0", "108"))!!
        assertEquals(9.0, result.average, 0.001)
        assertEquals(2, result.gradeCount)
        assertFalse(result.isAttested)
    }

    @Test
    fun `invalid quarters and impossible target grades are ignored`() {
        val year = GradeForecastCalculator.predictAnnual(listOf(8, 0, -1, 12))!!
        assertEquals(1, year.quartersCount)
        assertEquals(8, year.predictedYearMark)
        assertFalse(year.isComplete)
        assertNull(GradeForecastCalculator.calculateRequiredMarks(listOf(8), 0))
        assertNull(GradeForecastCalculator.calculateRequiredMarks(listOf(8), 9, 11))
    }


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

    @Test
    fun `parses and counts double marks as two separate marks`() {
        assertEquals(listOf(9, 7), GradeForecastCalculator.parseMarkString("9/7"))
        assertEquals(listOf(10, 8), GradeForecastCalculator.parseMarkString("10 / 8"))

        val forecast = GradeForecastCalculator.predictFromMarkStrings(listOf("9/7", "8"))
        assertNotNull(forecast)
        assertEquals(3, forecast!!.gradeCount)
        assertTrue(forecast.isAttested)
        assertEquals(8.0, forecast.average, 0.001)
        assertEquals(8, forecast.roundedMark)
    }

    @Test
    fun `simulates disabling original marks and adding virtual marks`() {
        val sim = GradeForecastCalculator.calculateSimulation(
            originalMarks = listOf(5, 9, 9),
            disabledOriginalIndices = setOf(0),
            addedMarks = listOf(10)
        )
        assertNotNull(sim)
        assertEquals(3, sim!!.gradeCount)
        assertEquals(28.0 / 3.0, sim.average, 0.001)
        assertEquals(9, sim.roundedMark)
        assertTrue(sim.isAttested)

        val underAttested = GradeForecastCalculator.calculateSimulation(
            originalMarks = listOf(9, 8, 7),
            disabledOriginalIndices = setOf(0),
            addedMarks = emptyList()
        )
        assertNotNull(underAttested)
        assertFalse(underAttested!!.isAttested)
        assertEquals(1, underAttested.marksNeededForAttestation)
    }

    @Test
    fun `detects borderline averages near half point`() {
        assertTrue(GradeForecastCalculator.isBorderlineAverage(8.50))
        assertTrue(GradeForecastCalculator.isBorderlineAverage(7.46))
        assertFalse(GradeForecastCalculator.isBorderlineAverage(8.20))
    }
}

