package by.schoolbypro.data.parser

import by.schoolbypro.data.model.DayEntry
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.WeekEntry
import by.schoolbypro.forecast.GradeForecastCalculator
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.time.LocalDate
import java.util.Locale

/**
 * Parses the HTML fragment returned by
 * GET /pupil/{id}/dnevnik/quarter/{quarterId}[/week/{date}]
 */
object DiaryWeekParser {

    // Homework is written in Russian or Belarusian depending on the
    // subject/teacher, so both spellings are needed:
    //   RU: контрольная / проверочная / самостоятельная
    //   BE: кантрольная / праверачная / самастойная
    // (?iu): Unicode-aware case-insensitive matching. Plain IGNORE_CASE is ASCII-only on
    // the JVM, so uppercase Cyrillic homework ("КОНТРОЛЬНАЯ") would be missed in unit tests
    // (Android's ICU-backed regex happens to match it, but the code must not rely on that).
    private val TEST_KEYWORDS = Regex(
        "(?iu)(?<!\\p{L})(контрольн|провероч|самостоятельн|кантрольн|праверачн|самастойн)",
    )
    private val LESSON_NUMBER = Regex("^(\\d+)\\.\\s*(.*)$", RegexOption.DOT_MATCHES_ALL)
    private val TABLE_ID_DATE_REGEX = Regex("(\\d{2})\\.(\\d{2})\\.(\\d{2,4})")

    fun parse(html: String): WeekEntry {
        val doc = Jsoup.parse(html)

        val hasExtendedPackage = doc.selectFirst("div.db_limited_message") == null

        val weekId = doc.selectFirst("div.db_week")?.id()

        val absenceNumbers = doc.select("div.db_absences > p > b")
        val missedLessons = absenceNumbers.getOrNull(0)?.text()?.trim()?.toIntOrNull()
        val missedUnexcused = absenceNumbers.getOrNull(1)?.text()?.trim()?.toIntOrNull()

        val signedText = doc.selectFirst("div.db_signature .signed")?.text()?.trim()
        val isSigned = signedText != null && !signedText.lowercase(Locale.ROOT).contains("не подписано")

        val prevWeek = doc.selectFirst("a[prev_week_id]")
            ?.attr("prev_week_id")?.takeIf { it.isNotBlank() }
        val nextWeek = doc.selectFirst("a[next_week_id]")
            ?.attr("next_week_id")?.takeIf { it.isNotBlank() }

        val dateMatch = Regex("\\d{4}-\\d{2}-\\d{2}").find(weekId.orEmpty())
        val parsedWeekDate = dateMatch?.let { runCatching { LocalDate.parse(it.value) }.getOrNull() }

        val dayBlocks = doc.select("div.db_days")
        val visibleBlocks = dayBlocks.filterNot {
            it.attr("style").replace(" ", "").contains("display:none")
        }
        val chosenBlock = visibleBlocks.lastOrNull() ?: dayBlocks.lastOrNull()

        val days = dedupedDays(chosenBlock, parsedWeekDate)

        return WeekEntry(
            weekId = weekId,
            weekDate = parsedWeekDate,
            hasExtendedPackage = hasExtendedPackage,
            missedLessons = missedLessons,
            missedUnexcused = missedUnexcused,
            isSigned = isSigned,
            prevWeekDate = prevWeek?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            nextWeekDate = nextWeek?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            days = days,
        )
    }

    private fun dedupedDays(block: Element?, weekMonday: LocalDate?): List<DayEntry> {
        val byKey = LinkedHashMap<String, DayEntry>()
        block?.select("div.db_day")?.forEach { dayDiv ->
            val table = dayDiv.selectFirst("table.db_table") ?: return@forEach
            val dayLabel = table.selectFirst("thead th.lesson")?.text()?.trim()
            val tableId = table.id().takeIf { it.isNotBlank() }
            val key = tableId ?: dayLabel ?: return@forEach
            val parsedDate = parseDayDate(tableId, dayLabel, weekMonday)
            val lessons = table.select("tbody tr").mapNotNull { parseLesson(it) }
            byKey[key] = DayEntry(
                label = dayLabel,
                lessons = lessons,
                dateIso = parsedDate?.toString()
            )
        }
        return byKey.values.toList()
    }

    internal fun parseDayDate(tableId: String?, dayLabel: String?, weekMonday: LocalDate?): LocalDate? {
        // 1. Parse from table id (e.g. db_table_28.09.26 or db_table_10.12.2026)
        if (!tableId.isNullOrBlank()) {
            val match = TABLE_ID_DATE_REGEX.find(tableId)
            if (match != null) {
                val day = match.groupValues[1].toIntOrNull()
                val month = match.groupValues[2].toIntOrNull()
                val rawYear = match.groupValues[3].toIntOrNull()
                if (day != null && month != null && rawYear != null) {
                    val year = if (rawYear < 100) 2000 + rawYear else rawYear
                    runCatching { return LocalDate.of(year, month, day) }
                }
            }
        }

        // 2. Parse from numeric DD.MM[.YYYY] inside dayLabel
        if (!dayLabel.isNullOrBlank()) {
            val fullMatch = TABLE_ID_DATE_REGEX.find(dayLabel)
            if (fullMatch != null) {
                val day = fullMatch.groupValues[1].toIntOrNull()
                val month = fullMatch.groupValues[2].toIntOrNull()
                val rawYear = fullMatch.groupValues[3].toIntOrNull()
                if (day != null && month != null && rawYear != null) {
                    val year = if (rawYear < 100) 2000 + rawYear else rawYear
                    runCatching { return LocalDate.of(year, month, day) }
                }
            }

            // 3. Parse weekday offset from weekMonday
            if (weekMonday != null) {
                val lower = dayLabel.lowercase(Locale.ROOT)
                val offset = when {
                    lower.contains("понедельник") || lower.contains("панядзелак") -> 0L
                    lower.contains("вторник") || lower.contains("аўторак") -> 1L
                    lower.contains("среда") || lower.contains("серада") -> 2L
                    lower.contains("четверг") || lower.contains("чацвер") -> 3L
                    lower.contains("пятница") || lower.contains("пятніца") -> 4L
                    lower.contains("суббота") || lower.contains("субота") -> 5L
                    lower.contains("воскресенье") || lower.contains("нядзеля") -> 6L
                    else -> null
                }
                if (offset != null) return weekMonday.plusDays(offset)
            }
        }

        return null
    }

    private fun parseLesson(row: Element): Lesson? {
        val lessonSpan = row.selectFirst("td.lesson span") ?: return null
        val lessonText = lessonSpan.text().trim()
        if (lessonText.isEmpty()) return null

        val match = LESSON_NUMBER.find(lessonText)
        val number = match?.groupValues?.get(1)?.toIntOrNull()
        val subject = match?.groupValues?.get(2)?.trim()?.takeIf { it.isNotEmpty() } ?: lessonText

        val htEl = row.selectFirst("td.ht")
        val htTextEl = htEl?.selectFirst(".ht-text")
        val homework = htTextEl?.text()?.trim()?.takeIf { it.isNotEmpty() }

        val links = htEl?.select("a[href]")
            ?.map { it.attr("href").trim() }
            ?.filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("javascript:") }
            ?.distinct()
            ?: emptyList()

        val hasAttachment = htEl?.selectFirst(".attachments_dropdown, .icon-tags, a[href*='/attachments/'], a[href*='/file/'], a[download], [data-attachment]") != null
            || links.any { it.contains("attachment", ignoreCase = true) || it.contains("/file/", ignoreCase = true) }

        val markBoxes = row.select("td.mark .mark_box")
        val rawMark = if (markBoxes.isNotEmpty()) {
            val tokens = markBoxes.flatMap { box ->
                val strongs = box.select("strong")
                    .map { it.text().trim() }
                    .filter { it.isNotEmpty() }
                if (strongs.isNotEmpty()) {
                    strongs.map { normalizeRawMark(it) }.filter { it.isNotEmpty() }
                } else {
                    val textVal = normalizeRawMark(box.text().trim())
                    if (textVal.isNotEmpty()) listOf(textVal) else emptyList()
                }
            }
            tokens.joinToString("/")
        } else {
            normalizeRawMark(row.selectFirst("td.mark")?.text()?.trim().orEmpty())
        }

        val mark = rawMark.takeIf { it.isNotEmpty() }
        val parsedGrades = mark?.let { GradeForecastCalculator.parseMarkString(it) }.orEmpty()
        val grade = mark?.toIntOrNull()?.takeIf { it in 1..10 }
            ?: parsedGrades.firstOrNull()
        val looksLikeUpcomingTest = homework != null && TEST_KEYWORDS.containsMatchIn(homework)

        val lesson = Lesson(
            number = number,
            subject = subject,
            homework = homework,
            homeworkLinks = links,
            hasAttachment = hasAttachment,
            grade = grade,
            mark = mark,
            looksLikeUpcomingTest = looksLikeUpcomingTest,
        )
        return lesson.takeUnless { it.isBlankSlot }
    }

    private fun normalizeRawMark(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        // Normalize "9 / 7", "9, 7", "9\n7" or 2+ separated marks into "9/7[/...]"
        val tokens = trimmed.split(Regex("[/\\\\,;\\s]+")).filter { it.isNotEmpty() }
        if (tokens.size >= 2 && tokens.all { it.toIntOrNull() in 1..10 }) {
            return tokens.joinToString("/")
        }
        return trimmed
    }
}
