package by.schoolbypro.data.parser

import by.schoolbypro.data.model.TermMarkItem
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object TermMarksParser {
    private val rowNumber = Regex("^\\d+\\.\\s*")
    private val nonSubjects = listOf(
        "предмет", "четверть", "средний балл", "поведение", "подпись",
        "прадмет", "чвэрць", "сярэдні бал", "паводзіны", "подпіс"
    )

    fun parse(html: String): List<TermMarkItem> {
        val doc = Jsoup.parse(html)
        val left = doc.selectFirst("table.ltable")
        val right = doc.selectFirst("table.mtable")
        if (left != null || right != null) {
            // The two tables are joined by position. Never reinterpret a partial
            // marks table as a desktop report, where column one is the subject.
            if (left == null || right == null) return emptyList()
            val subjects = left.bodyRows().mapNotNull { subjectName(it.text()) }
            val marks = right.bodyRows().filter { it.hasClass("marks") }
            if (subjects.size != marks.size) return emptyList()
            return subjects.mapIndexed { index, subject ->
                parseRow(subject, marks[index].dataCells(), mobile = true) ?: return emptyList()
            }
        }

        // Layout, maintenance and weekly diary tables can precede the actual
        // report. Only accept a plain table when its headings identify it.
        val table = doc.selectFirst("table.db_last_table, table.report_card")
            ?: doc.select("table").firstOrNull { it.isReportTable() }
            ?: return emptyList()
        val items = mutableListOf<TermMarkItem>()
        for (row in table.bodyRows()) {
            val cells = row.dataCells()
            val label = cells.firstOrNull()?.text() ?: continue
            if (label.isBlank() && cells.drop(1).any { it.text().isNotBlank() }) return emptyList()
            val name = subjectName(label) ?: continue
            items += parseRow(name, cells.drop(1), mobile = false) ?: return emptyList()
        }
        return items
    }

    private fun Element.bodyRows(): List<Element> = select("tbody > tr").filter { it.closest("table") == this }

    private fun Element.dataCells(): List<Element> = children().filter { it.normalName() == "td" }

    private fun Element.isReportTable(): Boolean {
        if (selectFirst("td.lesson, th.lesson, td.ht") != null) return false
        // db_table is also used for schedules. Neither the class nor the column
        // count alone identifies a report. Ignore headings of nested tables.
        val headings = select("th, thead td").filter { it.closest("table") == this }.map { it.text().trim() }
        return headings.any { it.contains("предмет", true) || it.contains("прадмет", true) } &&
            (headings.containsAll(listOf("I", "II", "III", "IV")) || headings.containsAll(listOf("1", "2", "3", "4")))
    }

    private fun subjectName(text: String): String? {
        val name = text.trim().replace(rowNumber, "").trim()
        if (name.none { it.isLetter() } || nonSubjects.any { name.contains(it, ignoreCase = true) }) return null
        return name
    }

    private fun parseRow(subject: String, cells: List<Element>, mobile: Boolean): TermMarkItem? {
        // An empty cell means ungraded. Missing columns mean the page is incomplete.
        if (cells.size < 4) return null
        fun mark(index: Int): String? {
            val cell = cells.getOrNull(index) ?: return null
            val box = cell.selectFirst(".mark_box strong, strong, .mark_box, span") ?: cell
            return box.text().trim().takeUnless { it.isBlank() || it == "-" || it == "—" }
        }
        // The eight-column mobile layout includes an extra average before the year.
        val year = if (mobile && cells.size >= 8) 5 else 4
        val hasExam = cells.size >= year + 3
        return TermMarkItem(
            subject = subject,
            quarter1 = mark(0),
            quarter2 = mark(1),
            quarter3 = mark(2),
            quarter4 = mark(3),
            yearMark = mark(year),
            examMark = if (hasExam) mark(year + 1) else null,
            finalMark = mark(if (hasExam) year + 2 else year + 1)
                ?: if (mobile && cells.size > 8) mark(cells.lastIndex) else null
        )
    }
}
