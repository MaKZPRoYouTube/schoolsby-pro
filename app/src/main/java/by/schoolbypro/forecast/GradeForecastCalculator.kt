package by.schoolbypro.forecast

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Predicts a quarter/year mark from periodic grades in schools.by.
 *
 * Rules (Belarusian educational standards):
 * 1. Arithmetic mean with standard mathematical rounding (>= .5 rounds up).
 * 2. Official Belarusian rule: minimum of 3 marks required for quarterly attestation.
 *    If < 3 marks, the student is marked as "Н/А" (не аттестован).
 * 3. Double marks (e.g. "9/7" for essays/dictations) count as TWO separate marks (9 and 7).
 * 4. What-if simulation: supports adding virtual marks, disabling/removing existing marks,
 *    and calculating how many marks of a certain value (e.g. 9 or 10) are needed to reach target T.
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

    fun parseMarkString(markStr: String): List<Int> {
        val trimmed = markStr.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Normalize slash/backslash/space-separated double marks like "9/7", "9 / 7", "9\\7"
        if (trimmed.contains("/") || trimmed.contains("\\") || trimmed.contains(" ")) {
            val parsed = trimmed
                .split(Regex("[/\\\\\\s]+"))
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it in 1..10 }
            if (parsed.isNotEmpty()) return parsed
        }

        val single = trimmed.toIntOrNull()
        return if (single != null) expandSingleMark(single) else emptyList()
    }

    fun expandSingleMark(grade: Int): List<Int> {
        if (grade <= 0) return emptyList()
        if (grade <= 10) return listOf(grade)
        val s = grade.toString()
        val result = mutableListOf<Int>()
        var i = 0
        while (i < s.length) {
            if (i + 1 < s.length && s[i] == '1' && s[i + 1] == '0') {
                result.add(10)
                i += 2
            } else {
                val digit = s[i].digitToIntOrNull()
                if (digit == null || digit !in 1..9) return emptyList()
                result.add(digit)
                i += 1
            }
        }
        return result
    }

    fun expandMarks(grades: List<Int>): List<Int> {
        if (grades.all { it in 1..10 }) return grades
        return grades.flatMap { expandSingleMark(it) }
    }

    fun predict(periodGrades: List<Int>): Forecast? {
        if (periodGrades.isEmpty()) return null
        val expandedGrades = expandMarks(periodGrades)
        if (expandedGrades.isEmpty()) return null
        val average = expandedGrades.average()
        val count = expandedGrades.size
        return Forecast(
            average = average,
            roundedMark = average.roundToInt().coerceIn(1, 10),
            gradeCount = count,
            isAttested = count >= MIN_MARKS_FOR_ATTESTATION,
            marksNeededForAttestation = maxOf(0, MIN_MARKS_FOR_ATTESTATION - count),
        )
    }

    fun predictFromMarkStrings(markStrings: List<String>): Forecast? {
        val expanded = markStrings.flatMap { parseMarkString(it) }
        return predict(expanded)
    }

    fun calculateSimulation(
        originalMarks: List<Int>,
        disabledOriginalIndices: Set<Int>,
        addedMarks: List<Int>
    ): Forecast? {
        val activeOriginals = originalMarks.filterIndexed { index, _ -> !disabledOriginalIndices.contains(index) }
        val combined = activeOriginals + addedMarks
        return predict(combined)
    }

    fun isBorderlineAverage(average: Double): Boolean {
        if (average < 1.0) return false
        val frac = average - floor(average)
        return abs(frac - 0.5) <= 0.06
    }

    fun predictAnnual(quarterMarks: List<Int>): AnnualForecast? {
        val valid = quarterMarks.filter { it in 1..10 }
        if (valid.isEmpty()) return null
        val average = valid.average()
        return AnnualForecast(
            average = average,
            predictedYearMark = average.roundToInt().coerceIn(1, 10),
            quartersCount = valid.size,
            isComplete = valid.size >= 4,
        )
    }

    /**
     * Calculates the minimum number of [gradeToGet] marks needed to raise the current
     * average to reach [targetMark] (which requires an average of at least targetMark - 0.5).
     */
    fun calculateRequiredMarks(
        periodGrades: List<Int>,
        targetMark: Int,
        gradeToGet: Int = 10,
    ): RequiredMarksAdvice? {
        if (targetMark !in 1..10 || gradeToGet !in 1..10) return null
        val expandedGrades = expandMarks(periodGrades)
        val targetThreshold = targetMark - 0.5
        val n = expandedGrades.size
        val sum = expandedGrades.sum()

        if (n > 0 && (sum.toDouble() / n) >= targetThreshold) {
            return RequiredMarksAdvice(
                targetMark = targetMark,
                requiredMarkValue = gradeToGet,
                marksCountNeeded = 0,
            )
        }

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
