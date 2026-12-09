package by.schoolbypro.forecast

import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Predicts a quarter/year mark from periodic grades in schools.by.
 *
 * Rules:
 * 1. Arithmetic mean with standard mathematical rounding (>= .5 rounds up).
 * 2. Official Belarusian rule: minimum of 3 marks required for quarterly attestation.
 *    If < 3 marks, the student is marked as "Н/А" (не аттестован).
 * 3. What-if simulation: calculates how many marks of a certain value (e.g., 9 or 10)
 *    are needed to reach target mark T.
 */
object GradeForecastCalculator {

    const val MIN_MARKS_FOR_ATTESTATION = 3

    data class Forecast(
        val average: Double,
        val roundedMark: Int,
        val gradeCount: Int,
        val isAttested: Boolean,
        val marksNeededForAttestation: Int,
    )

    data class AnnualForecast(
        val average: Double,
        val predictedYearMark: Int,
        val quartersCount: Int,
        val isComplete: Boolean,
    )

    data class RequiredMarksAdvice(
        val targetMark: Int,
        val requiredMarkValue: Int,
        val marksCountNeeded: Int,
    )

    fun predict(periodGrades: List<Int>): Forecast? {
        if (periodGrades.isEmpty()) return null
        val average = periodGrades.average()
        val count = periodGrades.size
        return Forecast(
            average = average,
            roundedMark = average.roundToInt().coerceIn(1, 10),
            gradeCount = count,
            isAttested = count >= MIN_MARKS_FOR_ATTESTATION,
            marksNeededForAttestation = maxOf(0, MIN_MARKS_FOR_ATTESTATION - count),
        )
    }

    fun predictAnnual(quarterMarks: List<Int>): AnnualForecast? {
        if (quarterMarks.isEmpty()) return null
        val average = quarterMarks.average()
        return AnnualForecast(
            average = average,
            predictedYearMark = average.roundToInt().coerceIn(1, 10),
            quartersCount = quarterMarks.size,
            isComplete = quarterMarks.size >= 4,
        )
    }

    /**
     * Calculates the minimum number of [gradeToGet] marks needed to raise the current
     * average to reach [targetMark] (which requires an average of at least targetMark - 0.5).
     *
     * Formula:
     * (sum + k * gradeToGet) / (n + k) >= targetThreshold
     * sum + k * gradeToGet >= targetThreshold * n + k * targetThreshold
     * k * (gradeToGet - targetThreshold) >= targetThreshold * n - sum
     * k >= (targetThreshold * n - sum) / (gradeToGet - targetThreshold)
     */
    fun calculateRequiredMarks(
        periodGrades: List<Int>,
        targetMark: Int,
        gradeToGet: Int = 10,
    ): RequiredMarksAdvice? {
        val targetThreshold = targetMark - 0.5
        val n = periodGrades.size
        val sum = periodGrades.sum()

        // If target is already achieved:
        if (n > 0 && (sum.toDouble() / n) >= targetThreshold) {
            return RequiredMarksAdvice(
                targetMark = targetMark,
                requiredMarkValue = gradeToGet,
                marksCountNeeded = 0,
            )
        }

        // If gradeToGet is less than or equal to targetThreshold, we can never reach it
        if (gradeToGet <= targetThreshold) return null

        val numerator = targetThreshold * n - sum
        val denominator = gradeToGet - targetThreshold
        val needed = ceil(numerator / denominator).toInt()

        return RequiredMarksAdvice(
            targetMark = targetMark,
            requiredMarkValue = gradeToGet,
            marksCountNeeded = maxOf(1, needed),
        )
    }
}
