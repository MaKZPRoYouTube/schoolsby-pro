package by.schoolbypro.domain.model

import by.schoolbypro.data.model.Lesson
import java.time.LocalDate

data class DayWithLessons(
    val dayId: String,
    val label: String?,
    val lessons: List<Lesson>
)

data class SubjectSummary(
    val subject: String,
    val grades: List<Int>,
    val averageGrade: Double,
    val predictedGrade: Int,
    val isAttested: Boolean,
    val marksNeededForAttestation: Int
)

data class NewMarkEvent(
    val subject: String,
    val grade: Int,
    val dayLabel: String?
)
