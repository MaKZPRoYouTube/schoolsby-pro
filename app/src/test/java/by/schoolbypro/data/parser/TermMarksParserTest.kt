package by.schoolbypro.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TermMarksParserTest {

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
