package by.schoolbypro.data.parser

import by.schoolbypro.data.model.DiaryContainer
import by.schoolbypro.data.model.QuarterTab
import org.jsoup.Jsoup
import java.time.LocalDate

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

    fun parse(html: String, responseUrl: String? = null, today: LocalDate = LocalDate.now()): DiaryContainer {
        val doc = Jsoup.parse(html)
        val menu = doc.selectFirst("[id^=db_quarters_menu_]")
            ?: doc.selectFirst("ul[id*=quarters], ul.tabs2, .tabs2_wrap ul")
        val pupilId = menu?.id()?.let { QUARTERS_MENU_ID.find(it)?.groupValues?.get(1) }
            ?: PUPIL_REGEX.find(html)?.groupValues?.get(1)
            ?: responseUrl?.let { PUPIL_REGEX.find(it)?.groupValues?.get(1) }

        // 1. Current quarter ID from response URL (when server redirects to /quarter/XX)
        val urlQuarter = responseUrl?.let { QUARTER_REGEX.find(it)?.groupValues?.get(1) }

        // 2. Discover quarter IDs and detect if any element has class="current"
        val discoveredIds = mutableSetOf<String>()
        var currentQuarterIdFromHtml: String? = null

        // Links with quarter_id or href/src
        val linkElements = menu?.select("a")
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

        // With all four tabs present, ignore archive links elsewhere on the page.
        val completeMenu = menu != null && discoveredIds.size == 4
        (menu ?: doc).select(".current, .active").forEach { el ->
            val id = el.attr("quarter_id").takeIf { it.isNotBlank() }
                ?: QUARTER_REGEX.find(el.attr("src") + " " + el.attr("href"))?.groupValues?.get(1)
            if (id != null) {
                discoveredIds.add(id)
                currentQuarterIdFromHtml = id
            }
        }

        if (!completeMenu) {
            QUARTER_REGEX.findAll(menu?.html() ?: html).forEach { match ->
                discoveredIds.add(match.groupValues[1])
            }
            val weekQuarter = Regex("db_(?:week|current_week_link)_\\d+_(\\d+)").find(html)?.groupValues?.get(1)
            if (weekQuarter != null) {
                discoveredIds.add(weekQuarter)
                if (currentQuarterIdFromHtml == null) currentQuarterIdFromHtml = weekQuarter
            }
        }

        val currentQuarterIdFromUrl = urlQuarter?.takeIf { !completeMenu || it in discoveredIds }
        currentQuarterIdFromUrl?.let { discoveredIds.add(it) }

        // 3. Current quarter index by calendar date (Belarus school year rules)
        val calStatus = by.schoolbypro.domain.BelarusSchoolCalendar.getStatus(today = today)
        val currentQuarterIndexByDate = ((calStatus.quarterNumber ?: calStatus.nextQuarterNumber ?: 1) - 1)
            .coerceIn(0, 3)

        val numericIds = discoveredIds.mapNotNull { it.toIntOrNull() }.distinct().sorted()
        val activeAnchorId = (currentQuarterIdFromUrl ?: currentQuarterIdFromHtml)?.toIntOrNull()
        // Do not infer a new school year from an isolated archive link, mixed menus
        // or an incomplete list with no indication of the active quarter.
        if (numericIds.size != discoveredIds.size || numericIds.size !in 1..4 ||
            numericIds.first() <= 0 || (numericIds.size < 4 &&
                (activeAnchorId == null || numericIds.last() - numericIds.first() > 3))) {
            return DiaryContainer(pupilId, emptyList())
        }

        val finalQuarterIds = if (numericIds.size == 4) {
            numericIds.map { it.toString() }
        } else {
            // A mobile redirect may omit the current link or expose only quarters 1–2.
            val anchor = activeAnchorId ?: return DiaryContainer(pupilId, emptyList())
            val index = if (numericIds.size == 2 && anchor == numericIds.last()) 1 else currentQuarterIndexByDate
            val base = (anchor - index).coerceIn(maxOf(1, numericIds.last() - 3), numericIds.first())
            (0..3).map { (base + it).toString() }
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
                label = (index + 1).toString(),
                isCurrent = isCurrent
            )
        }

        return DiaryContainer(pupilId, quarters, hasInferredIds = numericIds.size < 4)
    }
}
