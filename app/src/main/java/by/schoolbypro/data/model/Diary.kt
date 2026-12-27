package by.schoolbypro.data.model

import by.schoolbypro.forecast.GradeForecastCalculator
import java.time.LocalDate

/** One lesson slot inside a day, as shown in the "Дневник" week table. */
data class Lesson(
    val number: Int?,
    val subject: String,
    val homework: String?,
    val homeworkLinks: List<String>,
    val hasAttachment: Boolean,
    /** Primary (first) periodic grade (1..10), if numerical. */
    val grade: Int?,
    /** Raw mark string (e.g. "10", "9/7", "н", "Н", "з", "б"). */
    val mark: String? = null,
    /** Best-effort guess from homework text keywords (RU + BE spellings). */
    val looksLikeUpcomingTest: Boolean,
) {
    /**
     * An empty numbered or placeholder row from the site's timetable:
     * no real subject name, task, mark or file. Strips Unicode/non-breaking spaces
     * (e.g. "&nbsp;" = \u00a0) that Kotlin's [trim] leaves intact.
     */
    val isBlankSlot: Boolean
        get() {
            val cleaned = subject.filterNot {
                it.isWhitespace() || it == '\u00a0' || it == '\u200b' || it == '\ufeff' ||
                    it == '.' || it == '-' || it == '—' || it == '–' || it == '·'
            }
            val onlyDigitsOrEmpty = cleaned.isEmpty() || cleaned.all { it.isDigit() }
            return onlyDigitsOrEmpty && homework.isNullOrBlank() &&
                mark.isNullOrBlank() && grade == null && homeworkLinks.isEmpty() && !hasAttachment
        }

    val isAbsent: Boolean
        get() = mark?.equals("н", ignoreCase = true) == true || mark?.equals("n", ignoreCase = true) == true

    /**
     * All numeric grades represented by this lesson's mark.
     * For example, "9/7" yields [9, 7] per Belarusian calculation rules.
     */
    val numericGrades: List<Int>
        get() {
            val fromMark = mark?.let { GradeForecastCalculator.parseMarkString(it) }.orEmpty()
            return if (fromMark.isNotEmpty()) {
                fromMark
            } else {
                grade?.let { GradeForecastCalculator.expandSingleMark(it) }.orEmpty()
            }
        }
}

data class DayEntry(
    val label: String?,
    val lessons: List<Lesson>,
    val dateIso: String? = null,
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
    /** Some mobile responses expose only the active id and a subset of the tabs. */
    val hasInferredIds: Boolean = false,
)
