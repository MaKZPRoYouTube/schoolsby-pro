package by.schoolbypro.data.model

import java.time.LocalDate

/** One lesson slot inside a day, as shown in the "Дневник" week table. */
data class Lesson(
    val number: Int?,
    val subject: String,
    val homework: String?,
    val homeworkLinks: List<String>,
    val hasAttachment: Boolean,
    /** Periodic (per-lesson) grade (1..10), if numerical. */
    val grade: Int?,
    /** Raw mark string (e.g. "10", "н", "Н", "з", "б"). */
    val mark: String? = null,
    /** Best-effort guess from homework text keywords (RU + BE spellings). */
    val looksLikeUpcomingTest: Boolean,
) {
    val isAbsent: Boolean
        get() = mark?.equals("н", ignoreCase = true) == true || mark?.equals("n", ignoreCase = true) == true
}

data class DayEntry(
    val label: String?,
    val lessons: List<Lesson>,
)

/** One week's worth of the diary, as returned for a given quarter. */
data class WeekEntry(
    val weekId: String?,
    val weekDate: LocalDate? = null,
    /** False when the "Расширенный пакет" banner is present on the page. */
    val hasExtendedPackage: Boolean,
    val missedLessons: Int?,
    val missedUnexcused: Int?,
    val isSigned: Boolean,
    val prevWeekDate: LocalDate?,
    val nextWeekDate: LocalDate?,
    val days: List<DayEntry>,
)

data class QuarterTab(
    val id: String,
    val label: String,
    val isCurrent: Boolean,
)

/** The outer /dnevnik response: which quarters exist and which is active. */
data class DiaryContainer(
    val pupilId: String?,
    val quarters: List<QuarterTab>,
)
