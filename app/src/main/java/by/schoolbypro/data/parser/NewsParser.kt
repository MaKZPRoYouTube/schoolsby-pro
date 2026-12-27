package by.schoolbypro.data.parser

import by.schoolbypro.data.model.NewsItem
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup

internal object NewsParser {
    private const val CARDS = ".sch_news_item, .news_item, article.news, div.news_block, .b-news-item"

    fun parse(html: String, finalUrl: String): List<NewsItem> {
        // The portal can redirect /news to /news/, changing where relative links lead.
        val page = finalUrl.toHttpUrl()
        return Jsoup.parse(html).select(CARDS).mapIndexed { index, card ->
            val heading = card.selectFirst(".news_title, .title, h2, h3")
            val anchor = heading?.selectFirst("a[href]") ?: card.selectFirst("a[href*='/news/']")
            val title = heading?.text()?.takeIf { it.isNotBlank() } ?: anchor?.text().orEmpty()
            val link = anchor?.attr("href")?.trim()?.let { resolveLink(page, it) }
            val date = card.selectFirst(".line_small small, .date, .news_date, time")?.text()
            val snippet = card.selectFirst(".text p, .text, .content, .news_text, p")?.text().orEmpty()
            val id = when {
                card.id().isNotBlank() -> "card:${card.id()}"
                link != null -> articleId(link)
                else -> "row:$index"
            }
            NewsItem(id, title, date, snippet, link?.toString())
        }
    }

    private fun resolveLink(page: HttpUrl, href: String): HttpUrl? {
        if (href.isEmpty() || href.startsWith('#') || href.any { it.isISOControl() }) return null
        val link = page.resolve(href) ?: return null
        if (link.username.isNotEmpty() || link.password.isNotEmpty()) return null
        return if (link.isHttps) link else link.newBuilder().scheme("https").build()
    }

    // Different schools, sections and query strings can share a final path segment.
    // Ignore the anchor and trailing slash for deduplication only, never for navigation.
    private fun articleId(link: HttpUrl): String = link.newBuilder()
        .fragment(null)
        .encodedPath(link.encodedPath.removeSuffix("/").ifEmpty { "/" })
        .build().toString()
}
