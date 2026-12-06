package by.schoolbypro.data.parser

import by.schoolbypro.data.model.DiaryContainer
import by.schoolbypro.data.model.QuarterTab
import org.jsoup.Jsoup
import java.time.LocalDate
import java.time.Month

/**
 * Parses the HTML fragment returned by GET /pupil/{id}/dnevnik
 * (the outer container: quarter tab bar + daybookController bootstrap).
 * Also handles mobile (/m/...) and full-page responses, reconstructing
 * all 4 quarters and accurately determining the active quarter.
 */
object DiaryContainerParser {
    private val QUARTERS_MENU_ID = Regex("^db_quarters_menu_(.+)$")
    private val QUARTER_REGEX = Regex("/quarter/(\\d+)")
    private val PUPIL_REGEX = Regex("/(?:m/)?pupil/(\\d+)")

    fun parse(html: String, responseUrl: String? = null): DiaryContainer {
        val doc = Jsoup.parse(html)
        val menu = doc.select("ul[id^=db_quarters_menu_], ul[id*=quarters], ul.tabs2, .tabs2_wrap ul").firstOrNull()
        val pupilId = menu?.id()?.let { QUARTERS_MENU_ID.find(it)?.groupValues?.get(1) }
            ?: PUPIL_REGEX.find(html)?.groupValues?.get(1)
            ?: responseUrl?.let { PUPIL_REGEX.find(it)?.groupValues?.get(1) }

        // 1. Current quarter ID from response URL (when server redirects to /quarter/XX)
        val currentQuarterIdFromUrl = responseUrl?.let { QUARTER_REGEX.find(it)?.groupValues?.get(1) }

        // 2. Discover quarter IDs and detect if any element has class="current"
        val discoveredIds = mutableSetOf<String>()
        var currentQuarterIdFromHtml: String? = null

        // Links with quarter_id or href/src
        val linkElements = menu?.select("a[quarter_id], a[src*='/quarter/'], a[href*='/quarter/'], li a, a")
            ?: doc.select("a[quarter_id], a[src*='/dnevnik/quarter/'], a[href*='/dnevnik/quarter/']")

        linkElements.forEach { a ->
            val id = a.attr("quarter_id").takeIf { it.isNotBlank() }
                ?: QUARTER_REGEX.find(a.attr("src") + " " + a.attr("href"))?.groupValues?.get(1)
            if (id != null) {
                discoveredIds.add(id)
                if (a.hasClass("current") || a.parent()?.hasClass("current") == true) {
                    currentQuarterIdFromHtml = id
                }
            }
        }

        // Check if any element with class="current" or class="active" has quarter_id attribute
        doc.select(".current, .active").forEach { el ->
            val id = el.attr("quarter_id").takeIf { it.isNotBlank() }
                ?: QUARTER_REGEX.find(el.attr("src") + " " + el.attr("href"))?.groupValues?.get(1)
            if (id != null) {
                discoveredIds.add(id)
                currentQuarterIdFromHtml = id
            }
        }

        // Search raw HTML for all quarter numbers (e.g. /quarter/92, /quarter/93, etc.)
        QUARTER_REGEX.findAll(html).forEach { match ->
            discoveredIds.add(match.groupValues[1])
        }

        // Also check week ID or current week link in HTML
        Regex("db_week_\\d+_(\\d+)_").find(html)?.groupValues?.get(1)?.let { discoveredIds.add(it) }
        Regex("db_current_week_link_\\d+_(\\d+)").find(html)?.groupValues?.get(1)?.let { discoveredIds.add(it) }

        currentQuarterIdFromUrl?.let { discoveredIds.add(it) }

        // 3. Current quarter index by calendar date (Belarus school year rules)
        val now = LocalDate.now()
        val currentQuarterIndexByDate = when (now.month) {
            Month.SEPTEMBER, Month.OCTOBER -> 0 // 1-я четверть
            Month.NOVEMBER, Month.DECEMBER -> 1 // 2-я четверть
            Month.JANUARY, Month.FEBRUARY, Month.MARCH -> 2 // 3-я четверть
            Month.APRIL, Month.MAY, Month.JUNE, Month.JULY, Month.AUGUST -> 3 // 4-я четверть
            else -> 0
        }

        val numericIds = discoveredIds.mapNotNull { it.toIntOrNull() }.sorted()

        // Reconstruct the 4 sequential quarter IDs
        val finalQuarterIds: List<String> = if (numericIds.isNotEmpty()) {
            val minId = numericIds.first()
            val maxId = numericIds.last()
            if (maxId - minId == 3) {
                // Exactly 4 quarters in range [minId..maxId] (e.g. 92, 93, 94, 95)
                (minId..maxId).map { it.toString() }
            } else if (numericIds.size >= 4) {
                numericIds.take(4).map { it.toString() }
            } else if (maxId - minId in 1..3) {
                // Incomplete set between minId and maxId (e.g. 92, 94, 95 missing 93): fill full 4-year sequence
                val base = minId
                (0..3).map { (base + it).toString() }
            } else {
                // Anchor to the discovered ID using the calendar quarter index
                val anchor = numericIds.first()
                val base = anchor - currentQuarterIndexByDate
                (0..3).map { (base + it).toString() }
            }
        } else {
            listOf("1", "2", "3", "4")
        }

        // Determine which quarter is current:
        // If currentQuarterIdFromUrl is present, prefer it (server redirect to current quarter)
        // Else if HTML marked an element .current, use it
        // Else use calendar date index
        val activeQuarterId = currentQuarterIdFromUrl
            ?: currentQuarterIdFromHtml
            ?: finalQuarterIds.getOrNull(currentQuarterIndexByDate)
            ?: finalQuarterIds.first()

        val quarters = finalQuarterIds.mapIndexed { index, qId ->
            val isCurrent = (qId == activeQuarterId)
            QuarterTab(
                id = qId,
                label = "${index + 1} четверть",
                isCurrent = isCurrent
            )
        }

        return DiaryContainer(pupilId = pupilId, quarters = quarters)
    }
}
