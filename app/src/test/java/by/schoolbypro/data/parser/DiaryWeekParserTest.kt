package by.schoolbypro.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

class DiaryWeekParserTest {

    private fun loadFixture(name: String): String =
        checkNotNull(DiaryWeekParserTest::class.java.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Fixture $name not found on test classpath"
        }.bufferedReader(Charsets.UTF_8).readText()

    private val week by lazy { DiaryWeekParser.parse(loadFixture("dnevnik_quarter_response.html")) }

    @Test
    fun `detects missing extended package from the payment banner`() {
        assertFalse(week.hasExtendedPackage)
    }

    @Test
    fun `reads absence counts and signature status`() {
        assertEquals(0, week.missedLessons)
        assertEquals(0, week.missedUnexcused)
        assertFalse(week.isSigned)
    }

    @Test
    fun `reads prev-next week navigation dates`() {
        assertEquals(LocalDate.of(2026, 9, 21), week.prevWeekDate)
        assertEquals(LocalDate.of(2026, 10, 5), week.nextWeekDate)
        val padded = DiaryWeekParser.parse("""<a prev_week_id=" 2026-09-21 " next_week_id=" 2026-10-05 "></a>""")
        assertEquals(week.prevWeekDate, padded.prevWeekDate)
        assertEquals(week.nextWeekDate, padded.nextWeekDate)
    }

    @Test
    fun `a numeric day and month take precedence over the weekday when table ids are absent`() {
        val monday = LocalDate.of(2026, 9, 7)
        assertEquals(monday.plusWeeks(1), DiaryWeekParser.parseDayDate(null, "Понедельник, 14.09", monday))
        assertEquals(monday.plusDays(1), DiaryWeekParser.parseDayDate(null, "Аўторак, 8", monday))
        val december = LocalDate.of(2026, 12, 28)
        assertEquals(LocalDate.of(2027, 1, 1), DiaryWeekParser.parseDayDate(null, "Пятніца, 01.01", december))
    }

    @Test
    fun `invalid dates cannot turn a broken link into the end of history or a bad date into a weekday`() {
        val page = loadFixture("dnevnik_quarter_response.html")
        for ((valid, invalid) in listOf(
            "2026-09-21" to "2026-09-31",
            "2026-09-28" to "2026-13-28",
            "db_table_28.09.26" to "db_table_31.09.26"
        )) {
            assertThrows(IOException::class.java) { DiaryWeekParser.parse(page.replace(valid, invalid)) }
        }
    }

    @Test
    fun `prefers the visible db_days block over the hidden duplicate`() {
        // The fixture deliberately contains the same Monday/Матем. cell
        // twice: grade 8 in the display-none block, grade 10 in the
        // visible one. The parser must surface 10.
        val monday = week.days.first { it.label?.contains("28") == true }
        val math = monday.lessons.first { it.subject == "Матем." }
        assertEquals(10, math.grade)
    }

    @Test
    fun `week id navigation and absences come from the same visible week as the lessons`() {
        val visible = loadFixture("dnevnik_quarter_response_duplicate_day.html")
        val stale = visible.replace("1000001_92", "2000002_93")
            .replace("2026-09-21", "2026-09-14").replace("2026-10-05", "2026-10-12")
            .replace("<b>0</b>", "<b>5</b>").replace("<strong>9</strong>", "<strong>6</strong>")
            .replace("Не подписано", "Подписано")
        for (html in listOf(
            "<div hidden>$stale</div>$visible",
            "$visible<div style='DISPLAY: none !important;'>$stale</div>"
        )) {
            val result = DiaryWeekParser.parse(html)
            assertEquals("db_week_1000001_92_2026-09-28", result.weekId)
            assertEquals(LocalDate.of(2026, 9, 21), result.prevWeekDate)
            assertEquals(LocalDate.of(2026, 10, 5), result.nextWeekDate)
            assertEquals(0, result.missedLessons)
            assertFalse(result.isSigned)
            assertEquals(9, result.days.single().lessons.single().grade)
        }
        assertThrows(IOException::class.java) { DiaryWeekParser.parse(visible + stale) }
    }

    @Test
    fun `a hidden duplicate alone cannot replace the visible timetable`() {
        val page = loadFixture("dnevnik_quarter_response_duplicate_day.html")
        val hidden = page.replace("class=\"db_days clearfix\"", "class=\"db_days clearfix\" style=\"display: none\"")
        assertTrue(DiaryWeekParser.parse(hidden).days.isEmpty())
    }

    @Test
    fun `duplicate day formats and hidden navigation do not add grades or change the previous week`() {
        val html = """
            <div class="db_week" id="db_week_1000001_92_2026-09-28">
                <a hidden prev_week_id="2026-09-14"></a><a prev_week_id="2026-09-21"></a>
                <div class="db_days">
                    <div class="db_day"><table class="db_table" id="db_table_28.09.26"></table></div>
                    <div class="db_day"><table class="db_table" id="db_table_28.09.2026">
                        <tr><td class="lesson"><span>1. Математика</span></td><td class="mark">9</td></tr>
                    </table></div>
                    <div class="db_day" hidden><table class="db_table" id="db_table_29.09.26"></table></div>
                </div>
            </div>
        """.trimIndent()
        val parsed = DiaryWeekParser.parse(html)
        assertEquals(LocalDate.of(2026, 9, 21), parsed.prevWeekDate)
        assertEquals(9, parsed.days.single().lessons.single().grade)
    }

    @Test
    fun `a Belarusian negative status means the week still awaits a signature`() {
        val page = loadFixture("dnevnik_quarter_response_duplicate_day.html")
        assertFalse(DiaryWeekParser.parse(page.replace("Не подписано", "Не падпісана")).isSigned)
        assertTrue(DiaryWeekParser.parse(page.replace("Не подписано", "Падпісана")).isSigned)
    }

    @Test
    fun `extracts homework attachment and links`() {
        val thursday = week.days.first { it.label?.startsWith("Четверг") == true }

        val rusYaz = thursday.lessons.first { it.subject == "Рус. яз." }
        assertTrue(rusYaz.hasAttachment)

        val history = thursday.lessons.first { it.subject.contains("Ист. Бел") }
        assertEquals(listOf("https://onlinetestpad.com/iio7z4co6c6pk"), history.homeworkLinks)
    }

    @Test
    fun `collapses a day repeated inside a single visible block, keeping the last mark`() {
        // Reported live: the same table id can appear twice inside ONE
        // visible db_days block (not just as a whole hidden vs visible
        // block). The first copy had 7, the second (correct) had 9.
        val duplicated = DiaryWeekParser.parse(loadFixture("dnevnik_quarter_response_duplicate_day.html"))
        val monday = duplicated.days.single { it.label?.contains("28") == true }
        val math = monday.lessons.single { it.subject == "Матем." }
        assertEquals(9, math.grade)
    }

    @Test
    fun `flags homework that mentions an upcoming test, in Russian or Belarusian`() {
        val monday = week.days.first { it.label?.contains("28") == true }
        // homework text is "...Падрыхтавцца да праверачнай работы" (Belarusian)
        val belYaz = monday.lessons.first { it.subject == "Бел. яз." }
        assertTrue(belYaz.looksLikeUpcomingTest)
    }

    @Test
    fun `parses multiple mark_box elements inside a single lesson`() {
        val html = """
            <div class="db_week" id="db_week_2026-12-07_2">
              <div class="db_days">
                <div class="db_day">
                  <table class="db_table" id="db_table_07.12.26">
                    <thead><tr><th class="lesson">Понедельник, 07.12</th></tr></thead>
                    <tbody>
                      <tr>
                        <td class="lesson"><span>1. Математика</span></td>
                        <td class="ht"><span class="ht-text">№ 12</span></td>
                        <td class="mark"><div class="mark_box"><strong>9</strong></div><div class="mark_box"><strong>10</strong></div></td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>
            </div>
        """.trimIndent()
        val parsed = DiaryWeekParser.parse(html)
        val math = parsed.days.single().lessons.single()
        assertEquals("9/10", math.mark)
        assertEquals(listOf(9, 10), math.numericGrades)
    }

    @Test
    fun `flags uppercase test homework in Russian and Belarusian`() {
        // Plain IGNORE_CASE is ASCII-only on the JVM: without the (?u) flag these would
        // only match on Android (ICU-backed regex) and fail in unit tests.
        val html = """
            <div class="db_week" id="db_week_2026-12-07_2">
              <div class="db_days">
                <div class="db_day">
                  <table class="db_table" id="db_table_07.12.26">
                    <thead><tr><th class="lesson">Понедельник, 07.12</th></tr></thead>
                    <tbody>
                      <tr>
                        <td class="lesson"><span>1. Математика</span></td>
                        <td class="ht"><span class="ht-text">ПОДГОТОВИТЬСЯ К КОНТРОЛЬНОЙ РАБОТЕ</span></td>
                        <td class="mark"></td>
                      </tr>
                      <tr>
                        <td class="lesson"><span>2. Хімія</span></td>
                        <td class="ht"><span class="ht-text">ПАДРЫХТАВАЦЦА ДА ПРАВЕРАЧНАЙ РАБОТЫ</span></td>
                        <td class="mark"></td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>
            </div>
        """.trimIndent()
        val lessons = DiaryWeekParser.parse(html).days.single().lessons
        assertTrue(lessons[0].looksLikeUpcomingTest)
        assertTrue(lessons[1].looksLikeUpcomingTest)
    }

    @Test
    fun `detects Russian test homework and ignores negated prefix false positives`() {
        val html = """
            <div class="db_week" id="db_week_2026-12-07_2">
              <div class="db_days">
                <div class="db_day">
                  <table class="db_table" id="db_table_07.12.26">
                    <thead><tr><th class="lesson">Понедельник, 07.12</th></tr></thead>
                    <tbody>
                      <tr>
                        <td class="lesson"><span>1. Физика</span></td>
                        <td class="ht"><span class="ht-text">Подготовиться к контрольной работе по § 5</span></td>
                        <td class="mark"></td>
                      </tr>
                      <tr>
                        <td class="lesson"><span>2. Химия</span></td>
                        <td class="ht"><span class="ht-text">Обычная неконтрольная работа, § 3</span><a href="task.pdf" download>PDF</a></td>
                        <td class="mark"></td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>
            </div>
        """.trimIndent()
        val lessons = DiaryWeekParser.parse(html).days.single().lessons
        assertTrue(lessons[0].looksLikeUpcomingTest)
        assertFalse(lessons[1].looksLikeUpcomingTest)
        assertTrue(lessons[1].hasAttachment)
    }
}
