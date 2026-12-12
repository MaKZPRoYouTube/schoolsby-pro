package by.schoolbypro.data.network

import by.schoolbypro.data.model.DiaryContainer
import by.schoolbypro.data.model.LoginResult
import by.schoolbypro.data.model.MessageDialog
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.PupilProfile
import by.schoolbypro.data.model.WeekEntry
import by.schoolbypro.data.parser.DiaryContainerParser
import by.schoolbypro.data.parser.DiaryWeekParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

interface SchoolsByRemoteDataSource {
    suspend fun login(username: String, password: String): Result<LoginResult>
    suspend fun getPupilProfile(subdomain: String, pupilId: String): Result<PupilProfile>
    suspend fun getDiaryContainer(subdomain: String, pupilId: String): Result<DiaryContainer>
    suspend fun getDiaryWeek(
        subdomain: String,
        pupilId: String,
        quarterId: String,
        weekDate: LocalDate? = null
    ): Result<WeekEntry>
    suspend fun getSchoolNews(subdomain: String): Result<List<NewsItem>>
    suspend fun getMessages(subdomain: String): Result<List<MessageDialog>>
    suspend fun getDiaryLastPage(subdomain: String, pupilId: String): Result<List<by.schoolbypro.data.model.TermMarkItem>>
}

class SchoolsByRemoteDataSourceImpl(
    private val cookieJar: PersistentCookieJar,
    private val client: OkHttpClient = createSchoolsByHttpClient(cookieJar)
) : SchoolsByRemoteDataSource {

    companion object {
        private const val BASE_URL = "https://schools.by"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
        private val PUPIL_URL_REGEX = Regex("https?://([a-zA-Z0-9_\\-]+)\\.schools\\.by/(?:m/)?pupil/(\\d+)")
        private val PUPIL_HREF_REGEX = Regex("/(?:m/)?pupil/(\\d+)")
        private val CLASS_REGEX = Regex("\\b(1[01]|[1-9])\\s*[«\"']?([А-ЯA-ZЁІЎа-яa-zёіў])[»\"']?")
        private val SUBDOMAIN_PATTERN = Regex("^[a-zA-Z0-9-]{1,63}$")
        private val PUPIL_ID_PATTERN = Regex("^\\d{1,12}$")

        internal fun validateSubdomain(raw: String): String {
            val trimmed = raw.trim()
            if (!SUBDOMAIN_PATTERN.matches(trimmed)) {
                throw SecurityException("Некорректный поддомен школы")
            }
            return trimmed
        }

        internal fun validatePupilId(raw: String): String {
            val trimmed = raw.trim()
            if (!PUPIL_ID_PATTERN.matches(trimmed)) {
                throw SecurityException("Некорректный идентификатор учащегося")
            }
            return trimmed
        }

        internal fun isAllowedSchoolsByHost(host: String): Boolean {
            val lower = host.lowercase()
            return lower == "schools.by" || lower.endsWith(".schools.by")
        }

        internal fun resolveSafeLoginPostUrl(rawAction: String): String {
            val trimmed = rawAction.trim()
            if (trimmed.isEmpty()) return "$BASE_URL/login"
            val candidate = when {
                trimmed.startsWith("https://") -> trimmed
                trimmed.startsWith("http://") -> "https://" + trimmed.removePrefix("http://")
                trimmed.startsWith("/") -> "$BASE_URL$trimmed"
                else -> "$BASE_URL/login"
            }
            val parsed = candidate.toHttpUrlOrNull()
            return if (parsed != null && parsed.isHttps && isAllowedSchoolsByHost(parsed.host)) {
                parsed.toString()
            } else {
                "$BASE_URL/login"
            }
        }

        fun Request.Builder.withBrowserHeaders(referer: String? = null): Request.Builder {
            header("User-Agent", USER_AGENT)
            header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
            header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")
            header("Sec-Ch-Ua", "\"Chromium\";v=\"128\", \"Not;A=Brand\";v=\"24\"")
            header("Sec-Ch-Ua-Mobile", "?1")
            header("Sec-Ch-Ua-Platform", "\"Android\"")
            header("Sec-Fetch-Site", if (referer != null) "same-origin" else "none")
            header("Sec-Fetch-Mode", "navigate")
            header("Sec-Fetch-Dest", "document")
            if (referer != null) {
                header("Referer", referer)
            }
            return this
        }
    }

    override suspend fun login(username: String, password: String): Result<LoginResult> =
        withContext(Dispatchers.IO) {
            try {
                val getLoginRequest = Request.Builder()
                    .url("$BASE_URL/login")
                    .header("User-Agent", USER_AGENT)
                    .build()

                val getLoginResponse = client.newCall(getLoginRequest).execute()
                val loginHtml = getLoginResponse.body?.string().orEmpty()
                getLoginResponse.close()

                val doc = Jsoup.parse(loginHtml)

                val formBuilder = FormBody.Builder()
                var hasCsrf = false

                doc.select("form input[type=hidden]").forEach { input ->
                    val name = input.attr("name")
                    val value = input.attr("value")
                    if (name.isNotBlank()) {
                        formBuilder.add(name, value)
                        if (name == "csrfmiddlewaretoken") hasCsrf = true
                    }
                }

                if (!hasCsrf) {
                    cookieJar.getCsrfToken()?.let {
                        formBuilder.add("csrfmiddlewaretoken", it)
                    }
                }

                formBuilder.add("username", username.trim())
                formBuilder.add("password", password)
                val formBody = formBuilder.build()

                val rawAction = doc.selectFirst("form[action*='login'], form")?.attr("action")?.trim().orEmpty()
                val postUrl = resolveSafeLoginPostUrl(rawAction)

                val postRequest = Request.Builder()
                    .url(postUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", "$BASE_URL/login")
                    .header("Origin", BASE_URL)
                    .post(formBody)
                    .build()

                val response = client.newCall(postRequest).execute()
                val responseUrl = response.request.url.toString()
                val responseBody = response.body?.string().orEmpty()
                val statusCode = response.code
                response.close()

                if (statusCode !in 200..399) {
                    return@withContext Result.failure(IOException("HTTP error $statusCode during login"))
                }

                if (responseUrl.contains("/captcha/") || responseBody.contains("captcha_response") || responseBody.contains("captcha_wrapper")) {
                    return@withContext Result.failure(IOException("schools.by запросил капчу (проверку на человека)"))
                }

                val directMatch = PUPIL_URL_REGEX.find(responseUrl)
                var subdomain = directMatch?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
                var pupilId = directMatch?.groupValues?.get(2)?.takeIf { it.isNotBlank() }

                val responseDoc = Jsoup.parse(responseBody)

                if (subdomain == null || pupilId == null) {
                    val bodyMatch = PUPIL_URL_REGEX.find(responseBody)
                    if (bodyMatch != null) {
                        subdomain = bodyMatch.groupValues[1].takeIf { it.isNotBlank() }
                        pupilId = bodyMatch.groupValues[2].takeIf { it.isNotBlank() }
                    }
                }

                if (subdomain == null || pupilId == null) {
                    val pupilAnchor = responseDoc.select("a[href*=/pupil/]").firstOrNull()
                    val href = pupilAnchor?.attr("href").orEmpty()
                    val matchInHref = PUPIL_URL_REGEX.find(href)
                    if (matchInHref != null) {
                        subdomain = matchInHref.groupValues[1]
                        pupilId = matchInHref.groupValues[2]
                    } else {
                        pupilId = PUPIL_HREF_REGEX.find(href)?.groupValues?.get(1)
                    }
                }

                if (subdomain == null) {
                    val schoolLink = responseDoc.select("a[href*=.schools.by]").map { it.attr("href") }
                        .firstOrNull { it.contains(".schools.by") && !it.contains("://schools.by") }
                    if (schoolLink != null) {
                        val subMatch = Regex("https?://([a-zA-Z0-9_\\-]+)\\.schools\\.by").find(schoolLink)
                        subdomain = subMatch?.groupValues?.get(1)
                    }
                }

                if (subdomain == null) {
                    val host = response.request.url.host
                    if (host.endsWith(".schools.by") && host != "schools.by") {
                        subdomain = host.removeSuffix(".schools.by")
                    }
                }

                if (subdomain.isNullOrBlank() || pupilId.isNullOrBlank()) {
                    val errorMsg = responseDoc.select(".errorlist, .alert-danger, .error_msg").text()
                    if (errorMsg.isNotBlank()) {
                        return@withContext Result.failure(IOException("Ошибка авторизации: $errorMsg"))
                    }
                    return@withContext Result.failure(IOException("Не удалось обнаружить профиль учащегося после входа"))
                }

                val initialProfile = extractProfileFromDoc(responseDoc)
                val fetchedProfile = if (initialProfile.className.isNullOrBlank() || initialProfile.schoolName.isNullOrBlank()) {
                    fetchPupilProfileInternal(subdomain, pupilId)
                } else {
                    null
                }

                Result.success(
                    LoginResult(
                        subdomain = subdomain,
                        pupilId = pupilId,
                        pupilName = fetchedProfile?.pupilName ?: initialProfile.pupilName,
                        schoolName = fetchedProfile?.schoolName ?: initialProfile.schoolName,
                        className = fetchedProfile?.className ?: initialProfile.className
                    )
                )
            } catch (e: Exception) {
                Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
            }
        }

    override suspend fun getPupilProfile(subdomain: String, pupilId: String): Result<PupilProfile> =
        withContext(Dispatchers.IO) {
            try {
                val profile = fetchPupilProfileInternal(subdomain, pupilId)
                    ?: return@withContext Result.failure(IOException("Не удалось загрузить профиль"))
                Result.success(profile)
            } catch (e: Exception) {
                Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
            }
        }

    private fun fetchPupilProfileInternal(subdomain: String, pupilId: String): PupilProfile? {
        return runCatching {
            val safeSub = validateSubdomain(subdomain)
            val safePupilId = validatePupilId(pupilId)
            val url = "https://$safeSub.schools.by/pupil/$safePupilId"
            val request = Request.Builder()
                .url(url)
                .withBrowserHeaders(referer = "https://$safeSub.schools.by/")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val html = response.body?.string().orEmpty()
                if (response.request.url.toString().contains("/captcha/")) return null
                extractProfileFromDoc(Jsoup.parse(html))
            }
        }.getOrNull()
    }

    private fun extractProfileFromDoc(doc: Document): PupilProfile {
        val pupilName = doc.select(
            ".profile_name, .user_name, .fio, .title_box h1, .pupil_info h1, h1"
        ).firstOrNull()?.text()?.trim()?.takeIf { it.isNotBlank() && !it.contains("Вход", ignoreCase = true) }

        val schoolName = doc.select(
            ".school_name, .site_title, .header_school_name, .school_title, .b-school-title"
        ).firstOrNull()?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property=og:site_name]")?.attr("content")?.trim()?.takeIf { it.isNotBlank() }

        // Try dedicated class links/badges first, then contextual text
        val classLinkText = doc.select("a[href*='/class/'], .class_name, .pupil_class, .class_title, .b-class-name")
            .firstOrNull()?.text()?.trim()
        val classFromLink = classLinkText?.let { extractClassToken(it) } ?: classLinkText?.takeIf { it.isNotBlank() && it.length <= 12 }

        val classFromContext = if (classFromLink.isNullOrBlank()) {
            val candidateText = doc.select(".profile_info, .pupil_info, .info_block, .pp_info, .title_box, .breadcrumbs, main, body")
                .firstOrNull()?.text().orEmpty()
            val labeledMatch = Regex("(?:Класс|Клас|учащ(?:ийся|аяся))[:\\s—-]*((?:1[01]|[1-9])\\s*[«\"']?[А-ЯA-ZЁІЎа-яa-zёіў][»\"']?)", RegexOption.IGNORE_CASE)
                .find(candidateText)
            labeledMatch?.groupValues?.get(1)?.trim()
                ?: extractClassToken(doc.select(".title_box, .breadcrumbs, .pupil_info").text())
        } else null

        val normalizedClass = (classFromLink ?: classFromContext)?.let { normalizeClassName(it) }

        return PupilProfile(
            pupilName = pupilName,
            schoolName = schoolName,
            className = normalizedClass
        )
    }

    private fun extractClassToken(text: String): String? {
        val match = CLASS_REGEX.find(text) ?: return null
        val num = match.groupValues[1]
        val letter = match.groupValues[2].uppercase()
        return "$num «$letter»"
    }

    private fun normalizeClassName(raw: String): String {
        return extractClassToken(raw) ?: raw.trim()
    }

    override suspend fun getDiaryContainer(
        subdomain: String,
        pupilId: String
    ): Result<DiaryContainer> = withContext(Dispatchers.IO) {
        try {
            val safeSub = validateSubdomain(subdomain)
            val safePupilId = validatePupilId(pupilId)
            val url = "https://$safeSub.schools.by/pupil/$safePupilId/dnevnik"
            val request = Request.Builder()
                .url(url)
                .withBrowserHeaders(referer = "https://$safeSub.schools.by/pupil/$safePupilId")
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "text/html, */*")
                .build()

            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("HTTP error ${response.code} fetching diary container"))
                }
                val html = response.body?.string().orEmpty()
                if (finalUrl.contains("/captcha/")) {
                    return@withContext Result.failure(IOException("schools.by запросил капчу (проверку на человека)"))
                }
                val container = DiaryContainerParser.parse(html, finalUrl)
                Result.success(container)
            }
        } catch (e: Exception) {
            Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
        }
    }

    override suspend fun getDiaryWeek(
        subdomain: String,
        pupilId: String,
        quarterId: String,
        weekDate: LocalDate?
    ): Result<WeekEntry> = withContext(Dispatchers.IO) {
        try {
            val safeSub = validateSubdomain(subdomain)
            val safePupilId = validatePupilId(pupilId)
            val safeQuarter = quarterId.trim().also {
                if (!Regex("^[a-zA-Z0-9_-]{1,24}$").matches(it)) {
                    throw SecurityException("Некорректный идентификатор четверти")
                }
            }
            val dateSuffix = if (weekDate != null) "/week/$weekDate" else ""
            val url = "https://$safeSub.schools.by/pupil/$safePupilId/dnevnik/quarter/$safeQuarter$dateSuffix"
            val referer = "https://$safeSub.schools.by/pupil/$safePupilId/dnevnik"
            val request = Request.Builder()
                .url(url)
                .withBrowserHeaders(referer = referer)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "text/html, */*")
                .build()

            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("HTTP error ${response.code} fetching diary week"))
                }
                val html = response.body?.string().orEmpty()
                if (finalUrl.contains("/captcha/")) {
                    return@withContext Result.failure(IOException("schools.by запросил капчу"))
                }
                val week = DiaryWeekParser.parse(html)
                Result.success(week)
            }
        } catch (e: Exception) {
            Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
        }
    }

    override suspend fun getSchoolNews(subdomain: String): Result<List<NewsItem>> =
        withContext(Dispatchers.IO) {
            try {
                val safeSub = validateSubdomain(subdomain)
                val url = "https://$safeSub.schools.by/news"
                val request = Request.Builder()
                    .url(url)
                    .withBrowserHeaders()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IOException("HTTP ${response.code} fetching news"))
                    }
                    val html = response.body?.string().orEmpty()
                    val doc = Jsoup.parse(html)
                    val items = mutableListOf<NewsItem>()

                    doc.select(".sch_news_item, .news_item, article.news, div.news_block, .b-news-item").forEachIndexed { index, el ->
                        val titleEl = el.selectFirst(".title a, h2 a, h3 a, .news_title") ?: el.selectFirst("a[href*='/news/']")
                        val title = titleEl?.text()?.trim() ?: el.selectFirst("h2, h3")?.text()?.trim() ?: "Новость"
                        val link = titleEl?.attr("href")?.trim()?.let { href ->
                            when {
                                href.startsWith("https://") -> href
                                href.startsWith("http://") -> "https://" + href.removePrefix("http://")
                                href.startsWith("/") -> "https://$safeSub.schools.by$href"
                                else -> null
                            }
                        }
                        val date = el.selectFirst(".line_small small, .date, .news_date, time")?.text()?.trim()
                        val snippet = el.selectFirst(".text p, .text, .content, .news_text, p")?.text()?.trim().orEmpty()
                        val id = el.id().takeIf { it.isNotBlank() } ?: link?.substringAfterLast("/")?.takeIf { it.isNotBlank() } ?: "news_$index"

                        items.add(NewsItem(id = id, title = title, date = date, snippet = snippet, url = link))
                    }

                    Result.success(items)
                }
            } catch (e: Exception) {
                Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
            }
        }

    override suspend fun getMessages(subdomain: String): Result<List<MessageDialog>> =
        withContext(Dispatchers.IO) {
            try {
                val safeSub = validateSubdomain(subdomain)
                val url = "https://$safeSub.schools.by/messages"
                val request = Request.Builder()
                    .url(url)
                    .withBrowserHeaders()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.code == 404) {
                        return@withContext Result.success(emptyList())
                    }
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IOException("HTTP ${response.code} fetching messages"))
                    }
                    val html = response.body?.string().orEmpty()
                    val doc = Jsoup.parse(html)
                    val dialogs = mutableListOf<MessageDialog>()

                    doc.select(".dialog_item, .dialog, .message_thread, tr.message_row").forEachIndexed { idx, el ->
                        val author = el.selectFirst(".author, .user, .sender_name")?.text()?.trim() ?: "Пользователь"
                        val preview = el.selectFirst(".preview, .text, .message_body")?.text()?.trim().orEmpty()
                        val timestamp = el.selectFirst(".date, .time, .timestamp")?.text()?.trim()
                        val isUnread = el.hasClass("unread") || el.selectFirst(".unread_badge") != null
                        val id = el.id().takeIf { it.isNotBlank() } ?: "dialog_$idx"

                        dialogs.add(
                            MessageDialog(
                                id = id,
                                author = author,
                                preview = preview,
                                timestamp = timestamp,
                                isUnread = isUnread
                            )
                        )
                    }

                    Result.success(dialogs)
                }
            } catch (e: Exception) {
                Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
            }
        }

    override suspend fun getDiaryLastPage(
        subdomain: String,
        pupilId: String
    ): Result<List<by.schoolbypro.data.model.TermMarkItem>> = withContext(Dispatchers.IO) {
        try {
            val safeSub = validateSubdomain(subdomain)
            val safePupilId = validatePupilId(pupilId)
            val url = "https://$safeSub.schools.by/pupil/$safePupilId/dnevnik/last-page"
            val referer = "https://$safeSub.schools.by/pupil/$safePupilId/dnevnik"
            val request = Request.Builder()
                .url(url)
                .withBrowserHeaders(referer = referer)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "text/html, */*")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("HTTP ${response.code} fetching last page"))
                }
                val html = response.body?.string().orEmpty()
                val marks = by.schoolbypro.data.parser.TermMarksParser.parse(html)
                Result.success(marks)
            }
        } catch (e: Exception) {
            Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
        }
    }
}

private fun createSchoolsByHttpClient(cookieJar: PersistentCookieJar): OkHttpClient {
    val trustManager = SchoolsByTlsSupport.createSchoolsByTrustManager()
    val sslContext = SchoolsByTlsSupport.createSslContext(trustManager)
    return OkHttpClient.Builder()
        .sslSocketFactory(sslContext.socketFactory, trustManager)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .cookieJar(cookieJar)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}
