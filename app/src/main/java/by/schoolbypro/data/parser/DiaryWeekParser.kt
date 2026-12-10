package by.schoolbypro.data.parser

import by.schoolbypro.data.model.DayEntry
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.WeekEntry
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.time.LocalDate

/**
 * Parses the HTML fragment returned by
 * GET /pupil/{id}/dnevnik/quarter/{quarterId}[/week/{date}]
 *
 * Known, recurring site quirk (confirmed across multiple real fetches,
 * cause still unconfirmed): the response can contain the same day more
 * than once — either as a whole extra `div.db_days` block (one of them
 * `style="display:none"`), or as repeated `div.db_day` entries inside
 * one block. The duplicate consistently carries a LOWER mark than the
 * real one (observed: ~2 points lower), never higher, and it always
 * appears earlier in the document than the correct value.
 *
 * We do not hardcode that "-2" — it's a symptom, not a rule, and relying
 * on a fixed offset would silently produce a wrong grade the day it
 * doesn't hold. Instead we rely on document order: prefer the
 * NOT-display:none `div.db_days` block, and within whichever block we
 * read, keep only the LAST `div.db_day` per calendar day (by its table
 * id, e.g. `db_table_28.09.26`) if a day repeats. See
 * DiaryWeekParserTest for both cases.
 */
object DiaryWeekParser {

    // Homework is written in Russian or Belarusian depending on the
    // subject/teacher, so both spellings are needed:
    //   RU: контрольная / проверочная / самостоятельная
    //   BE: кантрольная / праверачная / самастойная
    private val TEST_KEYWORDS = Regex(
        "контрольн|провероч|самостоятельн|кантрольн|праверачн|самастойн",
        RegexOption.IGNORE_CASE,
    )
    private val LESSON_NUMBER = Regex("^(\\d+)\\.\\s*(.*)$", RegexOption.DOT_MATCHES_ALL)

    fun parse(html: String): WeekEntry {
        val doc = Jsoup.parse(html)

        val hasExtendedPackage = doc.selectFirst("div.db_limited_message") == null

        val weekId = doc.selectFirst("div.db_week")?.id()

        val absenceNumbers = doc.select("div.db_absences > p > b")
        val missedLessons = absenceNumbers.getOrNull(0)?.text()?.trim()?.toIntOrNull()
        val missedUnexcused = absenceNumbers.getOrNull(1)?.text()?.trim()?.toIntOrNull()

        val signedText = doc.selectFirst("div.db_signature .signed")?.text()?.trim()
        val isSigned = signedText != null && !signedText.lowercase().contains("не подписано")

        val prevWeek = doc.selectFirst("a[prev_week_id]")
            ?.attr("prev_week_id")?.takeIf { it.isNotBlank() }
        val nextWeek = doc.selectFirst("a[next_week_id]")
            ?.attr("next_week_id")?.takeIf { it.isNotBlank() }

        val dayBlocks = doc.select("div.db_days")
        val visibleBlocks = dayBlocks.filterNot {
            it.attr("style").replace(" ", "").contains("display:none")
        }
        val chosenBlock = visibleBlocks.lastOrNull() ?: dayBlocks.lastOrNull()

        val days = dedupedDays(chosenBlock)

        val dateMatch = Regex("\\d{4}-\\d{2}-\\d{2}").find(weekId.orEmpty())
        val parsedWeekDate = dateMatch?.let { runCatching { LocalDate.parse(it.value) }.getOrNull() }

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

    /**
     * Parses every `div.db_day` in [block] and keeps only the LAST entry
     * per calendar day (keyed by the table's id, e.g. `db_table_28.09.26`,
     * falling back to the visible label if a table has no id). "Last in
     * document order" is deliberate: that's where the correct mark has
     * been observed to sit when a day is duplicated. Order of the
     * remaining days is preserved.
     */
    private fun dedupedDays(block: Element?): List<DayEntry> {
        val byKey = LinkedHashMap<String, DayEntry>()
        block?.select("div.db_day")?.forEach { dayDiv ->
            val table = dayDiv.selectFirst("table.db_table") ?: return@forEach
            val dayLabel = table.selectFirst("thead th.lesson")?.text()?.trim()
            val key = table.id().takeIf { it.isNotBlank() } ?: dayLabel ?: return@forEach
            val lessons = table.select("tbody tr").mapNotNull { parseLesson(it) }
            byKey[key] = DayEntry(label = dayLabel, lessons = lessons) // last wins
        }
        return byKey.values.toList()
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
        
        // Extract all links within homework cell (including attachments dropdown and embedded links)
        val links = htEl?.select("a[href]")
            ?.map { it.attr("href").trim() }
            ?.filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("javascript:") }
            ?.distinct()
            ?: emptyList()

        val hasAttachment = htEl?.selectFirst(".attachments_dropdown, .icon-tags, a[href*='/attachments/'], a[href*='/file/']") != null
            || links.any { it.contains("attachment", ignoreCase = true) || it.contains("/file/", ignoreCase = true) }

        // Extract mark: can be a number (1..10), double mark (e.g. "10/8"), absence symbol ("н" / "Н") or special text
        val markBox = row.selectFirst("td.mark .mark_box")
        val rawMark = if (markBox != null) {
            val strongs = markBox.select("strong").map { it.text().trim() }.filter { it.isNotEmpty() }
            if (strongs.size > 1) {
                strongs.joinToString("/")
            } else {
                markBox.selectFirst("strong")?.text()?.trim()
                    ?: markBox.ownText().trim()
            }
        } else {
            row.selectFirst("td.mark")?.ownText()?.trim()
        }
        val mark = rawMark?.takeIf { it.isNotEmpty() }
        val grade = mark?.toIntOrNull()
            ?: mark?.split("/")?.firstOrNull()?.trim()?.toIntOrNull()
        val looksLikeUpcomingTest = homework != null && TEST_KEYWORDS.containsMatchIn(homework)

        return Lesson(
            number = number,
            subject = subject,
            homework = homework,
            homeworkLinks = links,
            hasAttachment = hasAttachment,
            grade = grade,
            mark = mark,
            looksLikeUpcomingTest = looksLikeUpcomingTest,
        )
    }
}
