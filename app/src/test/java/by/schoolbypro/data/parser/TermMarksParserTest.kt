package by.schoolbypro.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TermMarksParserTest {

    @Test
    fun `unrelated page tables are not report cards`() {
        val html = """
            <table><tr><td>Технические работы</td><td>До 18:00</td></tr></table>
            <table><tr><td>Пн</td><td>Вт</td><td>Ср</td><td>Чт</td><td>Пт</td></tr></table>
        """.trimIndent()
        assertTrue(TermMarksParser.parse(html).isEmpty())
        val diary = checkNotNull(javaClass.getResourceAsStream("/fixtures/dnevnik_quarter_response.html"))
            .bufferedReader().use { it.readText() }
        assertTrue(TermMarksParser.parse(diary).isEmpty())
    }

    @Test
    fun `desktop report takes precedence over layout tables and permits ungraded subjects`() {
        val html = """
            <table><tr><td>Раздел</td><td>Дневник</td></tr></table>
            <table class="report_card"><tr><td>Физика</td><td></td><td>-</td><td>—</td><td></td></tr></table>
        """.trimIndent()
        val item = TermMarksParser.parse(html).single()
        assertEquals("Физика", item.subject)
        assertNull(item.quarter1)
        assertNull(item.quarter2)
        assertNull(item.quarter3)
    }

    @Test
    fun `a plain report table can still be identified by its headings`() {
        val html = """
            <table><thead><tr><th>Предмет</th><th>I</th><th>II</th><th>III</th><th>IV</th></tr></thead>
            <tbody><tr><td>Алгебра</td><td>10</td><td></td><td></td><td></td></tr></tbody></table>
        """.trimIndent()
        assertEquals("10", TermMarksParser.parse(html).single().quarter1)
    }

    @Test
    fun `a wide diary table cannot mask the report inside a layout table`() {
        val schedule = """
            <table class="db_table"><tr><td>Кабинет</td><td>12</td><td>15</td><td>13</td><td>22</td></tr></table>
        """.trimIndent()
        assertTrue(TermMarksParser.parse(schedule).isEmpty())
        val report = """
            <table><tr><td>Дневник</td><td>
                <table class="db_table">
                    <tr><th>Прадмет</th><th>1</th><th>2</th><th>3</th><th>4</th></tr>
                    <tr><td>Фізіка</td><td>9</td><td></td><td></td><td></td></tr>
                </table>
            </td></tr></table>
        """.trimIndent()
        val item = TermMarksParser.parse(schedule + report).single()
        assertEquals("Фізіка", item.subject)
        assertEquals("9", item.quarter1)
    }

    @Test
    fun `a single mobile half cannot be completed from an unrelated desktop table`() {
        val other = """<table class="report_card"><tr><td>История</td><td>7</td><td></td><td></td><td></td></tr></table>"""
        val names = """<table class="ltable"><tr><td>Физика</td></tr></table>"""
        val marks = """<table class="mtable"><tr class="marks"><td>9</td><td></td><td></td><td></td></tr></table>"""
        assertTrue(TermMarksParser.parse(names + other).isEmpty())
        assertTrue(TermMarksParser.parse(marks + other).isEmpty())
    }

    @Test
    fun `unnamed desktop marks reject the entire report`() {
        val html = """
            <table class="db_last_table">
                <tr><td>Физика</td><td>9</td><td></td><td></td><td></td></tr>
                <tr><td></td><td>8</td><td>9</td><td></td><td></td></tr>
            </table>
        """.trimIndent()
        assertTrue(TermMarksParser.parse(html).isEmpty())
    }

    @Test
    fun `mobile report skips the average and keeps the year exam and final mark separate`() {
        val html = """
            <table class="ltable"><tr><td>1. Фізіка</td></tr><tr><td>Сярэдні бал</td></tr></table>
            <table class="mtable"><tr class="marks">
                <td>7</td><td>8</td><td>9</td><td>10</td><td>8,5</td><td>9</td><td>7</td><td>8</td>
            </tr></table>
        """.trimIndent()
        val item = TermMarksParser.parse(html).single()
        assertEquals("Фізіка", item.subject)
        assertEquals("9", item.yearMark)
        assertEquals("7", item.examMark)
        assertEquals("8", item.finalMark)
    }

    @Test
    fun `missing mobile rows must not turn the first mark into a subject name`() {
        val subjects = """<table class="ltable"><tr><td>История</td></tr><tr><td>Физика</td></tr></table>"""
        val marks = """<table class="mtable"><tr class="marks"><td>9</td><td>8</td><td></td><td></td></tr></table>"""
        assertTrue(TermMarksParser.parse(subjects + marks).isEmpty())
        assertTrue(TermMarksParser.parse(marks).isEmpty())
    }

    @Test
    fun `an incomplete grade row rejects the whole report`() {
        val html = """
            <table class="db_last_table">
                <tr><td>История</td><td>8</td><td>9</td><td>9</td><td>10</td></tr>
                <tr><td>Физика</td><td>7</td></tr>
            </table>
        """.trimIndent()
        assertTrue(TermMarksParser.parse(html).isEmpty())
        val mobile = """
            <table class="ltable"><tr><td>История</td></tr><tr><td>Физика</td></tr></table>
            <table class="mtable">
                <tr class="marks"><td>8</td><td>9</td><td>9</td><td>10</td></tr>
                <tr class="marks"><td>7</td></tr>
            </table>
        """.trimIndent()
        assertTrue(TermMarksParser.parse(mobile).isEmpty())
    }

    @Test
    fun `parses mobile two-table layout correctly`() {
        val html = """
            <div class="last_page">
                <table class="itable ltable">
                    <tr><th></th></tr>
                    <tr class="bg"><td>1. Английский язык</td></tr>
                    <tr><td>2. Астрономия</td></tr>
                    <tr class="bg"><td>3. Белорусская литература</td></tr>
                    <tr><td>Средний балл</td></tr>
                    <tr><td>Поведение</td></tr>
                </table>
                <table class="itable mtable" id="daybook-last-page-table-12345">
                    <tr><th>Отметки за четверть</th><th>Средняя</th><th>Годовая</th><th>Экз</th><th>Итог</th></tr>
                    <tr><th>I</th><th>II</th><th>III</th><th>IV</th></tr>
                    <tr class="marks">
                        <td>9</td><td></td><td></td><td></td><td></td><td></td><td></td><td></td>
                    </tr>
                    <tr class="marks">
                        <td>10</td><td></td><td></td><td></td><td></td><td></td><td></td><td></td>
                    </tr>
                    <tr class="marks">
                        <td>8</td><td></td><td></td><td></td><td></td><td></td><td></td><td></td>
                    </tr>
                    <tr><td>9.0</td><td></td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
                </table>
            </div>
        """.trimIndent()

        val items = TermMarksParser.parse(html)
        assertEquals(3, items.size)

        assertEquals("Английский язык", items[0].subject)
        assertEquals("9", items[0].quarter1)
        assertNull(items[0].quarter2)

        assertEquals("Астрономия", items[1].subject)
        assertEquals("10", items[1].quarter1)

        assertEquals("Белорусская литература", items[2].subject)
        assertEquals("8", items[2].quarter1)
    }

    @Test
    fun `parses desktop single table layout correctly`() {
        val html = """
            <table class="db_last_table">
                <tr><th>Предмет</th><th>I</th><th>II</th><th>III</th><th>IV</th><th>Год</th><th>Экз</th><th>Итог</th></tr>
                <tr>
                    <td>Математика</td>
                    <td><div class="mark_box"><strong>9</strong></div></td>
                    <td>-</td>
                    <td></td>
                    <td></td>
                    <td></td>
                    <td></td>
                    <td></td>
                </tr>
                <tr>
                    <td>Физика</td>
                    <td><div class="mark_box"><strong>10</strong></div></td>
                    <td></td>
                    <td></td>
                    <td></td>
                    <td></td>
                    <td></td>
                    <td></td>
                </tr>
            </table>
        """.trimIndent()

        val items = TermMarksParser.parse(html)
        assertEquals(2, items.size)
        assertEquals("Математика", items[0].subject)
        assertEquals("9", items[0].quarter1)
        assertNull(items[0].quarter2)
        assertEquals("Физика", items[1].subject)
        assertEquals("10", items[1].quarter1)
    }

    @Test
    fun `parses desktop table 6 7 and 8 column layouts without column spillover`() {
        val html = """
            <table class="db_last_table">
                <tr><th>Предмет</th><th>I</th><th>II</th><th>III</th><th>IV</th><th>Год</th><th>Экз</th><th>Итог</th></tr>
                <tr>
                    <td>Информатика</td>
                    <td>9</td><td>9</td><td>10</td><td>10</td><td>10</td>
                </tr>
                <tr>
                    <td>История Беларуси</td>
                    <td>8</td><td>9</td><td>9</td><td>9</td><td>9</td><td>9</td>
                </tr>
                <tr>
                    <td>Беларуская мова</td>
                    <td>8</td><td>8</td><td>9</td><td>9</td><td>9</td><td>10</td><td>9</td>
                </tr>
            </table>
        """.trimIndent()

        val items = TermMarksParser.parse(html)
        assertEquals(3, items.size)

        assertEquals("10", items[0].yearMark)
        assertNull(items[0].examMark)
        assertNull(items[0].finalMark)

        assertEquals("9", items[1].yearMark)
        assertNull(items[1].examMark)
        assertEquals("9", items[1].finalMark)

        assertEquals("9", items[2].yearMark)
        assertEquals("10", items[2].examMark)
        assertEquals("9", items[2].finalMark)
    }
}
