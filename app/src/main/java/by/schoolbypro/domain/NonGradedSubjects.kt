package by.schoolbypro.domain

import java.util.Locale

/**
 * Subjects that exist in the diary schedule but are never attested with marks
 * (class-homeroom hours in RU/BY schools). They must not surface as "N/A — needs
 * marks" risks, forecasts, or GPA inputs, otherwise the Классный час card
 * permanently shows up as an un-attested subject that can never be fixed.
 *
 * Matching is done on a normalized name (lowercase, letters/digits only), so
 * "Кл. час", "Кл.час", "Классный час" and "Класны час" all collapse to the
 * same key regardless of punctuation or spacing used by the portal.
 */
object NonGradedSubjects {

    private val exactNormalizedNames = setOf(
        "клчас",
        "классныйчас",
        "класнычас",
        "homeroom",
        "classhour"
    )

    fun isNonGraded(subject: String): Boolean {
        val normalized = subject.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
        if (normalized.isEmpty()) return false
        return normalized in exactNormalizedNames ||
            normalized.contains("классныйчас") ||
            normalized.contains("класнычас") ||
            normalized.startsWith("homeroom") ||
            normalized.contains("classhour")
    }
}
