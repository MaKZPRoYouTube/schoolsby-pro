package by.schoolbypro.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Official Republic of Belarus Ministry of Education academic calendar & grade-level rules.
 *
 * Includes:
 * - Official 2026/2027 (and 2025/2026 / adjacent academic years) quarter and holiday dates
 * - Automatic extraction of grade level (1..11) from class name (e.g. "10 «А»")
 * - May 25 graduation completion for 9th & 11th grades
 * - 10th-grade mandatory 10-day (60h) учебно-полевые сборы / медпрактика (May 26 – June 5),
 *   without which a student is not attested in ДПЮ and is not promoted to 11th grade
 * - Additional February winter break for 1st–2nd grades
 */
object BelarusSchoolCalendar {

    enum class AcademicPhase {
        QUARTER,
        HOLIDAYS,
        EXTRA_WINTER_BREAK_1_2,
        EXAMS_9_11,
        FIELD_CAMP_10,
        SUMMER_HOLIDAYS
    }

    enum class HolidayType {
        AUTUMN,
        WINTER,
        SPRING,
        EXTRA_WINTER,
        SUMMER
    }

    data class SchoolCalendarStatus(
        val phase: AcademicPhase,
        val quarterNumber: Int?,
        val holidayType: HolidayType?,
        val daysRemaining: Long,
        val progressFraction: Float,
        val phaseStart: LocalDate,
        val phaseEnd: LocalDate,
        val nextQuarterStart: LocalDate?,
        val nextQuarterNumber: Int?,
        val gradeLevel: Int?
    )

    private val GRADE_START_REGEX = Regex("^\\s*(1[01]|[1-9])(?=[^0-9]|$)")
    private val GRADE_ANY_REGEX = Regex("\\b(1[01]|[1-9])\\b")

    fun extractGradeLevel(className: String?): Int? {
        if (className.isNullOrBlank()) return null
        val match = GRADE_START_REGEX.find(className) ?: GRADE_ANY_REGEX.find(className)
        return match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..11 }
    }

    fun is10thGradeDpySubject(subjectName: String): Boolean {
        val lower = subjectName.lowercase(Locale.ROOT)
        return lower.contains("допризыв") ||
            lower.contains("дапрызыў") ||
            lower.contains("дпю") ||
            lower.contains("мед. подг") ||
            lower.contains("медицинск") ||
            lower.contains("медыцынск")
    }

    /**
     * Returns the official inclusive [LocalDate] range for the given quarter (1..4)
     * in the academic year determined by [referenceDate].
     */
    fun getQuarterDateRange(
        quarterNumber: Int,
        referenceDate: LocalDate = LocalDate.now(),
        gradeLevel: Int? = null
    ): ClosedRange<LocalDate>? {
        val academicStartYear = if (referenceDate.monthValue >= 9) referenceDate.year else referenceDate.year - 1
        val schedule = scheduleForAcademicYear(academicStartYear, gradeLevel)
        return when (quarterNumber) {
            1 -> schedule.q1Start..schedule.q1End
            2 -> schedule.q2Start..schedule.q2End
            3 -> schedule.q3Start..schedule.q3End
            4 -> schedule.q4Start..schedule.q4End
            else -> null
        }
    }

    /**
     * Checks whether the Monday–Sunday week containing [weekDate] overlaps the given [quarterNumber].
     * Used to keep week paging strictly within the boundaries of the selected quarter.
     */
    fun doesWeekOverlapQuarter(
        weekDate: LocalDate,
        quarterNumber: Int,
        referenceDate: LocalDate = LocalDate.now(),
        gradeLevel: Int? = null
    ): Boolean {
        // Diary paging uses the displayed Monday as its reference. The first
        // school week can start in August and still belong to September's Q1.
        val anchor = if (quarterNumber == 1) {
            referenceDate.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        } else referenceDate
        val range = getQuarterDateRange(quarterNumber, anchor, gradeLevel) ?: return true
        val monday = weekDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        return !sunday.isBefore(range.start) && !monday.isAfter(range.endInclusive)
    }

    fun getStatus(
        today: LocalDate = LocalDate.now(),
        className: String? = null
    ): SchoolCalendarStatus {
        val gradeLevel = extractGradeLevel(className)
        val academicStartYear = if (today.monthValue >= 9) today.year else today.year - 1
        val schedule = scheduleForAcademicYear(academicStartYear, gradeLevel)

        // Check if in extra February break for 1st–2nd grade
        if (gradeLevel != null && gradeLevel in 1..2 &&
            !today.isBefore(schedule.extraWinterStart) && !today.isAfter(schedule.extraWinterEnd)
        ) {
            return buildStatus(
                phase = AcademicPhase.EXTRA_WINTER_BREAK_1_2,
                quarterNumber = 3,
                holidayType = HolidayType.EXTRA_WINTER,
                today = today,
                start = schedule.extraWinterStart,
                end = schedule.extraWinterEnd,
                nextQuarterStart = schedule.extraWinterEnd.plusDays(1),
                nextQuarterNumber = 3,
                gradeLevel = gradeLevel
            )
        }

        // Q1
        if (!today.isBefore(schedule.q1Start) && !today.isAfter(schedule.q1End)) {
            return buildStatus(AcademicPhase.QUARTER, 1, null, today, schedule.q1Start, schedule.q1End, null, null, gradeLevel)
        }
        // Autumn holidays
        if (!today.isBefore(schedule.autumnStart) && !today.isAfter(schedule.autumnEnd)) {
            return buildStatus(AcademicPhase.HOLIDAYS, null, HolidayType.AUTUMN, today, schedule.autumnStart, schedule.autumnEnd, schedule.q2Start, 2, gradeLevel)
        }
        // Q2
        if (!today.isBefore(schedule.q2Start) && !today.isAfter(schedule.q2End)) {
            return buildStatus(AcademicPhase.QUARTER, 2, null, today, schedule.q2Start, schedule.q2End, null, null, gradeLevel)
        }
        // Winter holidays
        if (!today.isBefore(schedule.winterStart) && !today.isAfter(schedule.winterEnd)) {
            return buildStatus(AcademicPhase.HOLIDAYS, null, HolidayType.WINTER, today, schedule.winterStart, schedule.winterEnd, schedule.q3Start, 3, gradeLevel)
        }
        // Q3
        if (!today.isBefore(schedule.q3Start) && !today.isAfter(schedule.q3End)) {
            return buildStatus(AcademicPhase.QUARTER, 3, null, today, schedule.q3Start, schedule.q3End, null, null, gradeLevel)
        }
        // Spring holidays
        if (!today.isBefore(schedule.springStart) && !today.isAfter(schedule.springEnd)) {
            return buildStatus(AcademicPhase.HOLIDAYS, null, HolidayType.SPRING, today, schedule.springStart, schedule.springEnd, schedule.q4Start, 4, gradeLevel)
        }
        // Q4
        if (!today.isBefore(schedule.q4Start) && !today.isAfter(schedule.q4End)) {
            return buildStatus(AcademicPhase.QUARTER, 4, null, today, schedule.q4Start, schedule.q4End, null, null, gradeLevel)
        }

        // Grade 10 mandatory field camp / medical practice (May 26 – June 5)
        if (gradeLevel == 10 && !today.isBefore(schedule.camp10Start) && !today.isAfter(schedule.camp10End)) {
            return buildStatus(
                phase = AcademicPhase.FIELD_CAMP_10,
                quarterNumber = 4,
                holidayType = null,
                today = today,
                start = schedule.camp10Start,
                end = schedule.camp10End,
                nextQuarterStart = schedule.nextAcademicYearStart,
                nextQuarterNumber = 1,
                gradeLevel = gradeLevel
            )
        }

        // Grades 9 & 11 graduation exams window (May 26 – June 11)
        if ((gradeLevel == 9 || gradeLevel == 11) && !today.isBefore(schedule.examsStart) && !today.isAfter(schedule.examsEnd)) {
            return buildStatus(
                phase = AcademicPhase.EXAMS_9_11,
                quarterNumber = 4,
                holidayType = null,
                today = today,
                start = schedule.examsStart,
                end = schedule.examsEnd,
                nextQuarterStart = schedule.nextAcademicYearStart,
                nextQuarterNumber = 1,
                gradeLevel = gradeLevel
            )
        }

        // Summer holidays
        val summerStart = when (gradeLevel) {
            10 -> schedule.camp10End.plusDays(1)
            9, 11 -> schedule.examsEnd.plusDays(1)
            else -> schedule.q4End.plusDays(1)
        }
        val summerEnd = schedule.nextAcademicYearStart.minusDays(1)
        return buildStatus(
            phase = AcademicPhase.SUMMER_HOLIDAYS,
            quarterNumber = null,
            holidayType = HolidayType.SUMMER,
            today = today,
            start = summerStart,
            end = summerEnd,
            nextQuarterStart = schedule.nextAcademicYearStart,
            nextQuarterNumber = 1,
            gradeLevel = gradeLevel
        )
    }

    private fun buildStatus(
        phase: AcademicPhase,
        quarterNumber: Int?,
        holidayType: HolidayType?,
        today: LocalDate,
        start: LocalDate,
        end: LocalDate,
        nextQuarterStart: LocalDate?,
        nextQuarterNumber: Int?,
        gradeLevel: Int?
    ): SchoolCalendarStatus {
        val totalDays = maxOf(1L, ChronoUnit.DAYS.between(start, end) + 1)
        val elapsedDays = maxOf(0L, ChronoUnit.DAYS.between(start, today) + 1)
        val targetDate = when (phase) {
            AcademicPhase.QUARTER -> end
            // The exam card counts down to summer, not September.
            AcademicPhase.EXAMS_9_11, AcademicPhase.FIELD_CAMP_10 -> end.plusDays(1)
            else -> nextQuarterStart ?: end
        }
        val remaining = maxOf(0L, ChronoUnit.DAYS.between(today, targetDate))
        val progress = (elapsedDays.toFloat() / totalDays.toFloat()).coerceIn(0f, 1f)

        return SchoolCalendarStatus(
            phase = phase,
            quarterNumber = quarterNumber,
            holidayType = holidayType,
            daysRemaining = remaining,
            progressFraction = progress,
            phaseStart = start,
            phaseEnd = end,
            nextQuarterStart = nextQuarterStart,
            nextQuarterNumber = nextQuarterNumber,
            gradeLevel = gradeLevel
        )
    }

    private data class AcademicYearSchedule(
        val q1Start: LocalDate,
        val q1End: LocalDate,
        val autumnStart: LocalDate,
        val autumnEnd: LocalDate,
        val q2Start: LocalDate,
        val q2End: LocalDate,
        val winterStart: LocalDate,
        val winterEnd: LocalDate,
        val q3Start: LocalDate,
        val q3End: LocalDate,
        val extraWinterStart: LocalDate,
        val extraWinterEnd: LocalDate,
        val springStart: LocalDate,
        val springEnd: LocalDate,
        val q4Start: LocalDate,
        val q4End: LocalDate,
        val camp10Start: LocalDate,
        val camp10End: LocalDate,
        val examsStart: LocalDate,
        val examsEnd: LocalDate,
        val nextAcademicYearStart: LocalDate
    )

    private fun scheduleForAcademicYear(startYear: Int, gradeLevel: Int?): AcademicYearSchedule {
        val nextYear = startYear + 1
        val isUpperGradesEarlyEnd = gradeLevel == 9 || gradeLevel == 10 || gradeLevel == 11

        return when (startYear) {
            2025 -> AcademicYearSchedule(
                q1Start = LocalDate.of(2025, 9, 1),
                q1End = LocalDate.of(2025, 11, 1),
                autumnStart = LocalDate.of(2025, 11, 2),
                autumnEnd = LocalDate.of(2025, 11, 9),
                q2Start = LocalDate.of(2025, 11, 10),
                q2End = LocalDate.of(2025, 12, 24),
                winterStart = LocalDate.of(2025, 12, 25),
                winterEnd = LocalDate.of(2026, 1, 7),
                q3Start = LocalDate.of(2026, 1, 8),
                q3End = LocalDate.of(2026, 3, 21),
                extraWinterStart = LocalDate.of(2026, 2, 16),
                extraWinterEnd = LocalDate.of(2026, 2, 22),
                springStart = LocalDate.of(2026, 3, 22),
                springEnd = LocalDate.of(2026, 3, 29),
                q4Start = LocalDate.of(2026, 3, 30),
                q4End = if (isUpperGradesEarlyEnd) LocalDate.of(2026, 5, 25) else LocalDate.of(2026, 5, 31),
                camp10Start = LocalDate.of(2026, 5, 26),
                camp10End = LocalDate.of(2026, 6, 5),
                examsStart = LocalDate.of(2026, 5, 26),
                examsEnd = LocalDate.of(2026, 6, 11),
                nextAcademicYearStart = LocalDate.of(2026, 9, 1)
            )
            2026 -> AcademicYearSchedule(
                q1Start = LocalDate.of(2026, 9, 1),
                q1End = LocalDate.of(2026, 10, 31),
                autumnStart = LocalDate.of(2026, 11, 1),
                autumnEnd = LocalDate.of(2026, 11, 8),
                q2Start = LocalDate.of(2026, 11, 9),
                q2End = LocalDate.of(2026, 12, 24),
                winterStart = LocalDate.of(2026, 12, 25),
                winterEnd = LocalDate.of(2027, 1, 10),
                q3Start = LocalDate.of(2027, 1, 11),
                q3End = LocalDate.of(2027, 3, 20),
                extraWinterStart = LocalDate.of(2027, 2, 15),
                extraWinterEnd = LocalDate.of(2027, 2, 21),
                springStart = LocalDate.of(2027, 3, 21),
                springEnd = LocalDate.of(2027, 3, 28),
                q4Start = LocalDate.of(2027, 3, 29),
                q4End = if (isUpperGradesEarlyEnd) LocalDate.of(2027, 5, 25) else LocalDate.of(2027, 5, 31),
                camp10Start = LocalDate.of(2027, 5, 26),
                camp10End = LocalDate.of(2027, 6, 5),
                examsStart = LocalDate.of(2027, 5, 26),
                examsEnd = LocalDate.of(2027, 6, 11),
                nextAcademicYearStart = LocalDate.of(2027, 9, 1)
            )
            else -> AcademicYearSchedule(
                q1Start = LocalDate.of(startYear, 9, 1),
                q1End = LocalDate.of(startYear, 10, 31),
                autumnStart = LocalDate.of(startYear, 11, 1),
                autumnEnd = LocalDate.of(startYear, 11, 8),
                q2Start = LocalDate.of(startYear, 11, 9),
                q2End = LocalDate.of(startYear, 12, 24),
                winterStart = LocalDate.of(startYear, 12, 25),
                winterEnd = LocalDate.of(nextYear, 1, 10),
                q3Start = LocalDate.of(nextYear, 1, 11),
                q3End = LocalDate.of(nextYear, 3, 20),
                extraWinterStart = LocalDate.of(nextYear, 2, 15),
                extraWinterEnd = LocalDate.of(nextYear, 2, 21),
                springStart = LocalDate.of(nextYear, 3, 21),
                springEnd = LocalDate.of(nextYear, 3, 28),
                q4Start = LocalDate.of(nextYear, 3, 29),
                q4End = if (isUpperGradesEarlyEnd) LocalDate.of(nextYear, 5, 25) else LocalDate.of(nextYear, 5, 31),
                camp10Start = LocalDate.of(nextYear, 5, 26),
                camp10End = LocalDate.of(nextYear, 6, 5),
                examsStart = LocalDate.of(nextYear, 5, 26),
                examsEnd = LocalDate.of(nextYear, 6, 11),
                nextAcademicYearStart = LocalDate.of(nextYear, 9, 1)
            )
        }
    }
}
