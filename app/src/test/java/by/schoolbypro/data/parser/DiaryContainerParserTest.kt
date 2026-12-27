package by.schoolbypro.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryContainerParserTest {

    private fun loadFixture(name: String): String =
        checkNotNull(DiaryContainerParserTest::class.java.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Fixture $name not found on test classpath"
        }.bufferedReader(Charsets.UTF_8).readText()

    @Test
    fun `reads pupil id and the four quarter tabs`() {
        val container = DiaryContainerParser.parse(loadFixture("dnevnik_outer_response.html"))
        assertEquals("1000001", container.pupilId)
        assertEquals(listOf("92", "93", "94", "95"), container.quarters.map { it.id })
        assertTrue(container.quarters.first { it.id == "92" }.isCurrent)
        assertFalse(container.quarters.first { it.id == "93" }.isCurrent)
        assertFalse(container.hasInferredIds)
    }

    @Test
    fun `archive links outside a complete menu do not displace the current year`() {
        val archive = """<a class="active" href="/pupil/1000001/dnevnik/quarter/88">Archive</a>"""
        val result = DiaryContainerParser.parse(loadFixture("dnevnik_outer_response.html") + archive)
        assertEquals(listOf("92", "93", "94", "95"), result.quarters.map { it.id })
        assertEquals("92", result.quarters.single { it.isCurrent }.id)
    }

    @Test
    fun `mixed years and an isolated archive link are not usable menus`() {
        val links = (91..95).map { """<a href="/pupil/501/dnevnik/quarter/$it">$it</a>""" }
        assertTrue(DiaryContainerParser.parse(links.first()).quarters.isEmpty())
        assertTrue(DiaryContainerParser.parse(links.joinToString("")).quarters.isEmpty())
    }

    @Test
    fun `a response without quarter ids does not invent a replacement menu`() {
        val result = DiaryContainerParser.parse("<div></div>", "https://schools.by/pupil/501/dnevnik")
        assertEquals("501", result.pupilId)
        assertTrue(result.quarters.isEmpty())
    }

    @Test
    fun `reconstructs all four quarters when active quarter is in responseUrl and missing from links`() {
        // Simulates schools.by mobile redirect to quarter 93 where only other quarters (92, 94, 95) have links
        val html = """
            <div id="db_quarters_menu_2339973">
                <a href="/pupil/2339973/dnevnik/quarter/92">1 четверть</a>
                <span class="current">2 четверть</span>
                <a href="/pupil/2339973/dnevnik/quarter/94">3 четверть</a>
                <a href="/pupil/2339973/dnevnik/quarter/95">4 четверть</a>
            </div>
            <div id="db_week_2339973_93_2026-11-09"></div>
        """.trimIndent()

        val container = DiaryContainerParser.parse(
            html = html,
            responseUrl = "https://gymn27minsk.schools.by/m/pupil/2339973/dnevnik/quarter/93"
        )

        assertEquals("2339973", container.pupilId)
        assertEquals(listOf("92", "93", "94", "95"), container.quarters.map { it.id })
        assertFalse(container.quarters.first { it.id == "92" }.isCurrent)
        assertTrue(container.quarters.first { it.id == "93" }.isCurrent)
        assertFalse(container.quarters.first { it.id == "94" }.isCurrent)
        assertFalse(container.quarters.first { it.id == "95" }.isCurrent)
    }

    @Test
    fun `reconstructs incomplete quarter menu aligned to active anchor in numeric order`() {
        val html = """
            <div id="db_quarters_menu_501">
                <a href="/pupil/501/dnevnik/quarter/93">2 четверть</a>
                <a href="/pupil/501/dnevnik/quarter/92">1 четверть</a>
            </div>
        """.trimIndent()

        val container = DiaryContainerParser.parse(
            html = html,
            responseUrl = "https://schools.by/pupil/501/dnevnik/quarter/93"
        )

        assertEquals("501", container.pupilId)
        assertEquals(listOf("92", "93", "94", "95"), container.quarters.map { it.id })
        assertTrue(container.quarters[1].isCurrent)
        assertTrue(container.hasInferredIds)
    }
}
