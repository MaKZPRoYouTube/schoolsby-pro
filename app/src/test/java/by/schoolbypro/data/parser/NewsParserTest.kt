package by.schoolbypro.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NewsParserTest {
    private val page = "https://school.schools.by/news/"

    @Test
    fun `query identifies articles while fragments and a trailing slash only affect navigation`() {
        val links = listOf("item/?id=1#intro", "item?id=1", "item?id=2", "//other.school.test/news/item?id=1")
        val html = links.joinToString("") { """<article class="news"><h2><a href="$it">News</a></h2></article>""" }
        val items = NewsParser.parse(html, page)
        assertEquals("${page}item/?id=1#intro", items.first().url)
        assertEquals(items[0].id, items[1].id)
        assertEquals(3, items.distinctBy { it.id }.size)
        assertEquals("https://other.school.test/news/item?id=1", items.last().url)
    }

    @Test
    fun `external links in both kinds of news title open over https`() {
        val html = """
            <div class="news_block"><a class="news_title" href="http://library.example.test/">Library</a></div>
            <div class="b-news-item"><div class="title"><a href="//library.example.test/books/">Books</a></div>
            <time>Monday</time><p>New arrivals</p></div>
        """.trimIndent()
        val items = NewsParser.parse(html, page)
        assertEquals(listOf("Library", "Books"), items.map { it.title })
        assertEquals(listOf("https://library.example.test/", "https://library.example.test/books/"), items.map { it.url })
        assertEquals("Monday", items.last().date)
        assertEquals("New arrivals", items.last().snippet)
    }

    @Test
    fun `unusable links leave readable announcements in separate cards`() {
        for (link in listOf("", "#", "#top", "mailto:school@example.test", "https://user@example.test/")) {
            val html = """
                <div class="news_item"><h3><a href="$link">Assembly</a></h3></div>
                <div class="news_item"><p>Meeting</p></div>
            """.trimIndent()
            val items = NewsParser.parse(html, page)
            assertNull(items.first().url)
            assertEquals("Assembly", items.first().title)
            assertEquals("Meeting", items.last().snippet)
            assertNotEquals(items.first().id, items.last().id)
        }
    }
}
