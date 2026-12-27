package by.schoolbypro.data.parser

import by.schoolbypro.data.model.DayEntry
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.WeekEntry
import by.schoolbypro.forecast.GradeForecastCalculator
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.IOException
import java.time.DateTimeException
import java.time.DayOfWeek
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
    private val FULL_DATE = Regex("""(?<!\d)(\d{1,2})\.(\d{1,2})\.(\d{4}|\d{2})(?!\d)""")
    private val DAY_MONTH = Regex("""(?<!\d)(\d{1,2})\.(\d{1,2})(?!\d|\.\d)""")
    private val DISPLAY_NONE = Regex("""(?:^|;)\s*display\s*:\s*none\b""", RegexOption.IGNORE_CASE)
    private val UNSIGNED = Regex("""не\s+(?:подписан|падпісан)""", RegexOption.IGNORE_CASE)

    private fun Element.isHidden(): Boolean = generateSequence(this) { it.parent() }.any {
        it.hasAttr("hidden") || DISPLAY_NONE.containsMatchIn(it.attr("style"))
    }

    fun parse(html: String): WeekEntry = try {
        val doc = Jsoup.parse(html)

        // Desktop and mobile copies can coexist. The owner of the visible days
        // supplies the pupil id, navigation and signature as a single unit.
        val dayBlocks = doc.select("div.db_days").filterNot { it.isHidden() }
        val owners = dayBlocks.map { it.closest("div.db_week") }.distinct()
        if (owners.size > 1) throw IOException("Multiple visible diary weeks")
        val week = owners.singleOrNull()
        val scope = week ?: doc
        val hasExtendedPackage = doc.select("div.db_limited_message").all { it.isHidden() }

        val weekId = week?.id()

        val absenceNumbers = scope.select("div.db_absences > p > b").filterNot { it.isHidden() }
        val missedLessons = absenceNumbers.getOrNull(0)?.text()?.trim()?.toIntOrNull()
        val missedUnexcused = absenceNumbers.getOrNull(1)?.text()?.trim()?.toIntOrNull()

        val signedText = scope.select("div.db_signature .signed").firstOrNull { !it.isHidden() }?.text().orEmpty()
        val isSigned = signedText.isNotBlank() && !UNSIGNED.containsMatchIn(signedText)

        val prevWeek = scope.select("a[prev_week_id]").firstOrNull { !it.isHidden() }
            ?.attr("prev_week_id")?.trim()?.takeIf { it.isNotEmpty() }
        val nextWeek = scope.select("a[next_week_id]").firstOrNull { !it.isHidden() }
            ?.attr("next_week_id")?.trim()?.takeIf { it.isNotEmpty() }

        val dateMatch = Regex("\\d{4}-\\d{2}-\\d{2}").find(weekId.orEmpty())
        val parsedWeekDate = dateMatch?.let { LocalDate.parse(it.value).with(DayOfWeek.MONDAY) }

        val days = dedupedDays(dayBlocks.lastOrNull(), parsedWeekDate)

        WeekEntry(
            weekId = weekId,
            weekDate = parsedWeekDate,
            hasExtendedPackage = hasExtendedPackage,
            missedLessons = missedLessons,
            missedUnexcused = missedUnexcused,
            isSigned = isSigned,
            prevWeekDate = prevWeek?.let(LocalDate::parse),
            nextWeekDate = nextWeek?.let(LocalDate::parse),
            days = days,
        )
    } catch (e: DateTimeException) {
        // An invalid previous link must not look like the end of a quarter:
        // that would let a partial refresh replace the entire cached history.
        throw IOException("Invalid date in diary response", e)
    }

    private fun dedupedDays(block: Element?, weekMonday: LocalDate?): List<DayEntry> {
        val byKey = LinkedHashMap<String, DayEntry>()
        block?.select("div.db_day")?.forEach { dayDiv ->
            val table = dayDiv.select("table.db_table").firstOrNull { !it.isHidden() } ?: return@forEach
            val dayLabel = table.selectFirst("thead th.lesson")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            val tableId = table.id().takeIf { it.isNotBlank() }
            val parsedDate = parseDayDate(tableId, dayLabel, weekMonday)
            // An arbitrary table id is not evidence of a school day. A real
            // dated day can be empty, and may occur twice with different ids.
            val key = parsedDate?.toString() ?: dayLabel ?: return@forEach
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
        // Prefer the explicit date. Inferring a date from the weekday alone
        // would silently move a redirected Monday into the requested week.
        val fullDate = FULL_DATE.find(tableId.orEmpty()) ?: FULL_DATE.find(dayLabel.orEmpty())
        if (fullDate != null) {
            val (day, month, year) = fullDate.destructured
            val fullYear = if (year.length == 2) 2000 + year.toInt() else year.toInt()
            return LocalDate.of(fullYear, month.toInt(), day.toInt())
        }
        if (weekMonday == null || dayLabel.isNullOrBlank()) return null
        DAY_MONTH.find(dayLabel)?.let { match ->
            val (day, month) = match.destructured
            val year = if (weekMonday.monthValue == 12 && month.toInt() == 1) weekMonday.year + 1 else weekMonday.year
            return LocalDate.of(year, month.toInt(), day.toInt())
        }
        val lower = dayLabel.lowercase(Locale.ROOT)
        val offset = when {
            lower.contains("понедельник") || lower.contains("панядзелак") -> 0L
            lower.contains("вторник") || lower.contains("аўторак") -> 1L
            lower.contains("среда") || lower.contains("серада") -> 2L
            lower.contains("четверг") || lower.contains("чацвер") -> 3L
            lower.contains("пятница") || lower.contains("пятніца") -> 4L
            lower.contains("суббота") || lower.contains("субота") -> 5L
            lower.contains("воскресенье") || lower.contains("нядзеля") -> 6L
            else -> return null
        }
        return weekMonday.plusDays(offset)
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
