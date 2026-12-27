package by.schoolbypro.domain.model

import by.schoolbypro.data.model.Lesson

object NewMarkKeyBuilder {
    fun forLesson(
        dayId: String,
        lessonIndex: Int,
        lessonNumber: Int?,
        subject: String,
        markToken: String
    ): String = "${dayId}_${lessonIndex}_${lessonNumber}_${subject}_$markToken"

    fun extractLessonIndex(entityId: String, dayId: String, lessonNumber: Int?): Int {
        val withoutDay = entityId.removePrefix("${dayId}_")
        val afterNum = if (lessonNumber != null) {
            withoutDay.removePrefix("${lessonNumber}_")
        } else {
            val firstUnderscore = withoutDay.indexOf('_')
            if (firstUnderscore >= 0) withoutDay.substring(firstUnderscore + 1) else ""
        }
        return afterNum.substringBefore('_').toIntOrNull() ?: 0
    }
}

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
    val markDisplay: String = grade.toString(),
    val isTest: Boolean = false,
    val dateIso: String? = null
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
