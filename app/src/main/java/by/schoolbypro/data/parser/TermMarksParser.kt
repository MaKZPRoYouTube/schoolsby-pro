package by.schoolbypro.data.parser

import by.schoolbypro.data.model.TermMarkItem
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object TermMarksParser {

    fun parse(html: String): List<TermMarkItem> {
        val doc = Jsoup.parse(html)
        val items = mutableListOf<TermMarkItem>()

        fun extractMark(cell: Element?): String? {
            if (cell == null) return null
            val box = cell.selectFirst(".mark_box strong, strong, .mark_box, span") ?: cell
            val txt = box.text().trim()
            return txt.takeIf { it.isNotBlank() && it != "-" && it != "—" }
        }

        // Layout 1: Mobile two-table layout (table.ltable with subjects + table.mtable with marks)
        val lTable = doc.selectFirst("table.ltable")
        val mTable = doc.selectFirst("table.mtable")
        if (lTable != null && mTable != null) {
            val lRows = lTable.select("tbody tr").ifEmpty { lTable.select("tr") }
            val mRows = mTable.select("tbody tr").ifEmpty { mTable.select("tr") }

            val subjectRows = lRows.filter { row ->
                val txt = row.text().trim()
                txt.isNotBlank() &&
                        !txt.contains("предмет", ignoreCase = true) &&
                        !txt.contains("четверть", ignoreCase = true) &&
                        !txt.contains("средний балл", ignoreCase = true) &&
                        !txt.contains("поведение", ignoreCase = true) &&
                        !txt.contains("подпись", ignoreCase = true)
            }

            val marksRows = mRows.filter { it.hasClass("marks") }

            if (subjectRows.isNotEmpty() && marksRows.size == subjectRows.size) {
                for (i in subjectRows.indices) {
                    val sRow = subjectRows[i]
                    val mRow = marksRows[i]
                    val rawSubject = sRow.text().trim()
                    val subject = rawSubject.replace(Regex("^\\d+\\.\\s*"), "").trim()
                    val cells = mRow.select("td")
                    if (cells.isEmpty()) continue

                    val q1 = extractMark(cells.getOrNull(0))
                    val q2 = extractMark(cells.getOrNull(1))
                    val q3 = extractMark(cells.getOrNull(2))
                    val q4 = extractMark(cells.getOrNull(3))

                    val (year, exam, finalMark) = when {
                        cells.size >= 8 -> Triple(
                            extractMark(cells.getOrNull(5)),
                            extractMark(cells.getOrNull(6)),
                            extractMark(cells.getOrNull(7)) ?: extractMark(cells.lastOrNull())
                        )
                        cells.size == 7 -> Triple(
                            extractMark(cells.getOrNull(4)),
                            extractMark(cells.getOrNull(5)),
                            extractMark(cells.getOrNull(6))
                        )
                        cells.size == 6 -> Triple(
                            extractMark(cells.getOrNull(4)),
                            null,
                            extractMark(cells.getOrNull(5))
                        )
                        cells.size == 5 -> Triple(
                            extractMark(cells.getOrNull(4)),
                            null,
                            null
                        )
                        else -> Triple(null, null, null)
                    }

                    items.add(
                        TermMarkItem(
                            subject = subject,
                            quarter1 = q1,
                            quarter2 = q2,
                            quarter3 = q3,
                            quarter4 = q4,
                            yearMark = year,
                            examMark = exam,
                            finalMark = finalMark
                        )
                    )
                }
                return items
            }
        }

        // Layout 2: Single-table layout (desktop or combined table)
        val candidateTables = doc.select("table.db_last_table, table.db_table, table.report_card, table")
        val table = candidateTables.firstOrNull { tbl ->
            tbl.select("tr").any { tr -> tr.select("td").size >= 2 }
        } ?: return emptyList()

        val rows = table.select("tbody tr").ifEmpty { table.select("tr") }

        for (row in rows) {
            val ths = row.select("th")
            if (ths.size > 2) continue // Skip header row

            val cells = row.select("td")
            if (cells.size < 2) continue

            val subjectEl = cells.firstOrNull() ?: continue
            val rawSubject = subjectEl.text().trim()
            if (rawSubject.isBlank() ||
                rawSubject.contains("предмет", ignoreCase = true) ||
                rawSubject.contains("четверть", ignoreCase = true) ||
                rawSubject.contains("средний балл", ignoreCase = true) ||
                rawSubject.contains("поведение", ignoreCase = true) ||
                rawSubject.contains("подпись", ignoreCase = true)
            ) {
                continue
            }
            val subject = rawSubject.replace(Regex("^\\d+\\.\\s*"), "").trim()

            val q1 = extractMark(cells.getOrNull(1))
            val q2 = extractMark(cells.getOrNull(2))
            val q3 = extractMark(cells.getOrNull(3))
            val q4 = extractMark(cells.getOrNull(4))
            val (year, exam, finalMark) = when {
                cells.size >= 8 -> Triple(
                    extractMark(cells.getOrNull(5)),
                    extractMark(cells.getOrNull(6)),
                    extractMark(cells.getOrNull(7))
                )
                cells.size == 7 -> Triple(
                    extractMark(cells.getOrNull(5)),
                    null,
                    extractMark(cells.getOrNull(6))
                )
                cells.size == 6 -> Triple(
                    extractMark(cells.getOrNull(5)),
                    null,
                    null
                )
                else -> Triple(null, null, null)
            }

            items.add(
                TermMarkItem(
                    subject = subject,
                    quarter1 = q1,
                    quarter2 = q2,
                    quarter3 = q3,
                    quarter4 = q4,
                    yearMark = year,
                    examMark = exam,
                    finalMark = finalMark
                )
            )
        }

        return items
    }
}
