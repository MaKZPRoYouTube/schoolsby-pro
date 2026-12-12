package by.schoolbypro.domain.model

import by.schoolbypro.data.model.Lesson

data class DayWithLessons(
    val dayId: String,
    val label: String?,
    val lessons: List<Lesson>,
    val dateIso: String? = null
)

data class SubjectSummary(
    val subject: String,
    /** Individual expanded grades (e.g. "9/7" expanded to 9, 7). */
    val grades: List<Int>,
    /** Raw mark tokens as displayed in the diary (e.g. ["9/7", "10", "8"]). */
    val rawMarks: List<String> = grades.map { it.toString() },
    val averageGrade: Double,
    val predictedGrade: Int,
    val isAttested: Boolean,
    val marksNeededForAttestation: Int
)

data class NewMarkEvent(
    val subject: String,
    val grade: Int,
    val dayLabel: String?,
    val markDisplay: String = grade.toString()
)

data class QuarterMarkFeedItem(
    val key: String,
    val subject: String,
    val markDisplay: String,
    val numericGrades: List<Int>,
    val dayLabel: String?,
    val dateIso: String?,
    val isNew: Boolean
)

data class GpaTrendPoint(
    val dateLabel: String,
    val average: Double,
    val lastMark: String,
    val marksCount: Int
)
