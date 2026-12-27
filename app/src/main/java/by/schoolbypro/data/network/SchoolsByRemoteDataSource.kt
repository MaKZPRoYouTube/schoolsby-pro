package by.schoolbypro.data.network

import by.schoolbypro.data.model.DiaryContainer
import by.schoolbypro.data.model.LoginResult
import by.schoolbypro.data.model.MessageDialog
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.PupilProfile
import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.data.model.WeekEntry
import by.schoolbypro.data.parser.DiaryContainerParser
import by.schoolbypro.data.parser.DiaryWeekParser
import by.schoolbypro.data.parser.TermMarksParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import java.util.Locale

class CaptchaRequiredException(
    val captchaUrl: String,
    message: String = "schools.by requested a security check (captcha)"
) : IOException(message)

class SessionExpiredException(
    message: String = "Session expired, sign in again"
) : IOException(message)

/** Login was rejected or no pupil profile was found after submitting credentials. */
class AuthenticationException(message: String) : IOException(message)

/** The account data needed for a request is missing (user must sign in again). */
class NotAuthenticatedException(message: String) : IOException(message)

/** TLS validation failed (expired/mismatched certificate, proxy or VPN interception). */
class TlsCertificateException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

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
    suspend fun getDiaryLastPage(subdomain: String, pupilId: String): Result<List<TermMarkItem>>
}

class SchoolsByRemoteDataSourceImpl(
    private val cookieJar: PersistentCookieJar,
    cacheDirectory: File? = null,
    client: OkHttpClient = createSchoolsByHttpClient(cacheDirectory)
) : SchoolsByRemoteDataSource {

    private var sessionClient = client

    // Capture the cookie jar before dispatch. One client covers the entire operation,
    // including redirects, follow-up requests and retries. newBuilder shares the pool.
    private suspend fun <T> withPortalClient(block: OkHttpClient.() -> Result<T>): Result<T> {
        val cookies = cookieJar.requestCookies ?: return Result.failure(NotAuthenticatedException("Signed out"))
        return withContext(Dispatchers.IO) {
            val client = synchronized(this@SchoolsByRemoteDataSourceImpl) {
                if (sessionClient.cookieJar !== cookies) {
                    sessionClient = sessionClient.newBuilder().cookieJar(cookies).build()
                }
                sessionClient
            }
            val result = client.block()
            if (cookies === cookieJar.requestCookies) result else Result.failure(NotAuthenticatedException("Session ended"))
        }
    }

    private fun OkHttpClient.portalCall(request: Request): okhttp3.Call {
        if (cookieJar !== this@SchoolsByRemoteDataSourceImpl.cookieJar.requestCookies) {
            throw NotAuthenticatedException("Session ended")
        }
        return newCall(request)
    }

    companion object {
        private const val BASE_URL = "https://schools.by"
        const val SCHOOLS_BY_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

        private val PUPIL_URL_REGEX = Regex("https?://([a-zA-Z0-9_\\-]+)\\.schools\\.by/(?:m/)?pupil/(\\d+)")
        private val PUPIL_HREF_REGEX = Regex("/(?:m/)?pupil/(\\d+)")
        private val CLASS_REGEX = Regex("\\b(1[01]|[1-9])\\s*[«\"']?([А-ЯA-ZЁІЎа-яa-zёіў])[»\"']?")
        private val SUBDOMAIN_PATTERN = Regex("^[a-zA-Z0-9-]{1,63}$")
        private val PUPIL_ID_PATTERN = Regex("^\\d{1,12}$")

        internal fun validateSubdomain(raw: String): String {
            val trimmed = raw.trim()
            if (!SUBDOMAIN_PATTERN.matches(trimmed)) {
                throw SecurityException("Invalid school subdomain")
            }
            return trimmed
        }

        internal fun validatePupilId(raw: String): String {
            val trimmed = raw.trim()
            if (!PUPIL_ID_PATTERN.matches(trimmed)) {
                throw SecurityException("Invalid pupil id")
            }
            return trimmed
        }

        internal fun isAllowedSchoolsByHost(host: String): Boolean {
            val lower = host.lowercase(Locale.ROOT)
            return lower == "schools.by" || lower.endsWith(".schools.by")
        }

        internal fun resolveCaptchaUrl(subdomain: String?, finalUrl: String? = null): String {
            val candidate = finalUrl?.trim()?.toHttpUrlOrNull()
            if (candidate != null &&
                candidate.isHttps &&
                isAllowedSchoolsByHost(candidate.host) &&
                candidate.encodedPath.contains("/captcha", ignoreCase = true)
            ) {
                return candidate.toString()
            }
            val safeSub = subdomain?.trim()?.takeIf { SUBDOMAIN_PATTERN.matches(it) }
            return if (safeSub != null) {
                "https://$safeSub.schools.by/captcha/"
            } else {
                "$BASE_URL/captcha/"
            }
        }

        internal fun isCaptchaChallenge(finalUrl: String, html: String): Boolean {
            if (finalUrl.contains("/captcha/", ignoreCase = true)) return true
            val lowerHtml = html.lowercase(Locale.ROOT)
            return lowerHtml.contains("captcha_response") ||
                lowerHtml.contains("captcha_wrapper") ||
                lowerHtml.contains("id_captcha") ||
                lowerHtml.contains("g-recaptcha") ||
                lowerHtml.contains("smart-captcha") ||
                lowerHtml.contains("cf-challenge") ||
                lowerHtml.contains("challenge-form")
        }

        internal fun isLoginRedirect(finalUrl: String, html: String): Boolean {
            val parsedUrl = finalUrl.toHttpUrlOrNull()
            val path = parsedUrl?.encodedPath.orEmpty().lowercase(Locale.ROOT)
            if (path == "/login" || path.startsWith("/login/") || path.startsWith("/m/login")) {
                return true
            }
            if (html.isBlank()) return false
            val doc = Jsoup.parse(html)
            val hasLoginForm = doc.selectFirst(
                "form[action*='/login'], form[action='login'], form[action*='login'] input[name=password], form input[name=username]"
            ) != null
            val hasLogoutLink = doc.selectFirst("a[href*='/logout']") != null
            return hasLoginForm && !hasLogoutLink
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

        fun Request.Builder.withBrowserHeaders(
            referer: String? = null,
            isAjax: Boolean = false
        ): Request.Builder {
            header("User-Agent", SCHOOLS_BY_USER_AGENT)
            header(
                "Accept",
                if (isAjax) "text/html, */*; q=0.01" else "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
            )
            header("Accept-Language", "ru-RU,ru;q=0.9,be-BY;q=0.8,en-US;q=0.7,en;q=0.6")
            header("Sec-Ch-Ua", "\"Chromium\";v=\"128\", \"Not;A=Brand\";v=\"24\"")
            header("Sec-Ch-Ua-Mobile", "?1")
            header("Sec-Ch-Ua-Platform", "\"Android\"")
            header("Sec-Fetch-Site", if (referer != null) "same-origin" else "none")
            header("Sec-Fetch-Mode", if (isAjax) "cors" else "navigate")
            header("Sec-Fetch-Dest", if (isAjax) "empty" else "document")
            if (isAjax) {
                header("X-Requested-With", "XMLHttpRequest")
            } else {
                header("Upgrade-Insecure-Requests", "1")
            }
            if (referer != null) {
                header("Referer", referer)
            }
            return this
        }
    }

    /**
     * Silently warms up root clearance/CSRF cookies using full browser headers.
     */
    private fun OkHttpClient.warmUpClearanceCookies(baseUrl: String) {
        val urlsToWarm = linkedSetOf("$BASE_URL/", baseUrl)
        for (url in urlsToWarm) {
            val request = Request.Builder()
                .url(url)
                .withBrowserHeaders()
                .build()
            runCatching {
                portalCall(request).execute().use { response ->
                    response.body.string()
                }
            }
        }
    }

    private fun <T> OkHttpClient.executeAuthenticatedRequest(
        subdomain: String?,
        requestBuilder: () -> Request,
        transform: (finalUrl: String, html: String) -> T
    ): T {
        val safeSub = subdomain?.trim()?.takeIf { SUBDOMAIN_PATTERN.matches(it) }
        val warmUpBase = if (safeSub != null) "https://$safeSub.schools.by/" else "$BASE_URL/"

        for (attempt in 0..1) {
            portalCall(requestBuilder()).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val html = response.body.string()

                if (isCaptchaChallenge(finalUrl, html)) {
                    if (attempt == 0) {
                        warmUpClearanceCookies(warmUpBase)
                        return@use
                    }
                    throw CaptchaRequiredException(resolveCaptchaUrl(safeSub, finalUrl))
                }

                // HTTP errors are reported as-is, except 401/403 which may still carry a
                // login page (session expired). Checking the login form before the status
                // would misclassify every 404/500 error page containing one.
                if (!response.isSuccessful && response.code != 401 && response.code != 403) {
                    throw IOException("HTTP ${response.code} for $finalUrl")
                }

                if (isLoginRedirect(finalUrl, html)) {
                    throw SessionExpiredException()
                }

                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} for $finalUrl")
                }

                return transform(finalUrl, html)
            }
        }
        throw CaptchaRequiredException(resolveCaptchaUrl(safeSub))
    }

    override suspend fun login(username: String, password: String): Result<LoginResult> =
        withPortalClient {
            try {
                for (attempt in 0..1) {
                    val getLoginRequest = Request.Builder()
                        .url("$BASE_URL/login")
                        .withBrowserHeaders(referer = "$BASE_URL/")
                        .build()

                    var loginPageUrl = "$BASE_URL/login"
                    val loginHtml = portalCall(getLoginRequest).execute().use { resp ->
                        loginPageUrl = resp.request.url.toString()
                        val body = resp.body.string()
                        if (!resp.isSuccessful && resp.code >= 400) {
                            return@withPortalClient Result.failure(IOException("HTTP error ${resp.code} loading login page"))
                        }
                        body
                    }

                    if (isCaptchaChallenge(loginPageUrl, loginHtml)) {
                        if (attempt == 0) {
                            warmUpClearanceCookies("$BASE_URL/")
                            continue
                        }
                        return@withPortalClient Result.failure(
                            CaptchaRequiredException(resolveCaptchaUrl(null, loginPageUrl))
                        )
                    }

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
                        this@SchoolsByRemoteDataSourceImpl.cookieJar.getCsrfToken(cookieJar)?.let {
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
                        .withBrowserHeaders(referer = "$BASE_URL/login")
                        .header("Origin", BASE_URL)
                        .post(formBody)
                        .build()

                    var responseUrl = postUrl
                    var responseHost = postUrl.toHttpUrlOrNull()?.host.orEmpty()
                    var responseBody = ""
                    var statusCode = 0

                    portalCall(postRequest).execute().use { response ->
                        responseUrl = response.request.url.toString()
                        responseHost = response.request.url.host
                        responseBody = response.body.string()
                        statusCode = response.code
                    }

                    if (statusCode !in 200..399) {
                        return@withPortalClient Result.failure(IOException("HTTP error $statusCode during login"))
                    }

                    if (!isAllowedSchoolsByHost(responseHost)) {
                        return@withPortalClient Result.failure(
                            AuthenticationException("Unexpected redirect host after login")
                        )
                    }

                    if (isCaptchaChallenge(responseUrl, responseBody)) {
                        if (attempt == 0) {
                            warmUpClearanceCookies("$BASE_URL/")
                            continue
                        }
                        return@withPortalClient Result.failure(
                            CaptchaRequiredException(resolveCaptchaUrl(null, responseUrl))
                        )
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
                        if (responseHost.endsWith(".schools.by") && responseHost != "schools.by") {
                            subdomain = responseHost.removeSuffix(".schools.by")
                        }
                    }

                    if (subdomain.isNullOrBlank() || pupilId.isNullOrBlank()) {
                        val errorMsg = responseDoc.select(".errorlist, .alert-danger, .error_msg").text()
                        if (errorMsg.isNotBlank()) {
                            return@withPortalClient Result.failure(AuthenticationException("Authentication failed: $errorMsg"))
                        }
                        return@withPortalClient Result.failure(AuthenticationException("Pupil profile not found after login"))
                    }

                    // The portal controls these strings: validate before trusting them, so an
                    // unexpected address shape fails login with a clear error instead of
                    // poisoning later requests (e.g. underscore hosts OkHttp cannot parse).
                    val safeSubdomain = runCatching { validateSubdomain(subdomain) }.getOrNull()
                    val safePupilId = runCatching { validatePupilId(pupilId) }.getOrNull()
                    if (safeSubdomain == null || safePupilId == null) {
                        return@withPortalClient Result.failure(AuthenticationException("Unsupported school address after login"))
                    }

                    val initialProfile = extractProfileFromDoc(responseDoc)
                    val fetchedProfile = if (initialProfile.className.isNullOrBlank() || initialProfile.schoolName.isNullOrBlank()) {
                        runCatching { fetchPupilProfileInternal(safeSubdomain, safePupilId) }.getOrNull()
                    } else {
                        null
                    }

                    return@withPortalClient Result.success(
                        LoginResult(
                            subdomain = safeSubdomain,
                            pupilId = safePupilId,
                            pupilName = fetchedProfile?.pupilName ?: initialProfile.pupilName,
                            schoolName = fetchedProfile?.schoolName ?: initialProfile.schoolName,
                            className = fetchedProfile?.className ?: initialProfile.className
                        )
                    )
                }

                Result.failure(CaptchaRequiredException(resolveCaptchaUrl(null)))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
            }
        }

    override suspend fun getPupilProfile(subdomain: String, pupilId: String): Result<PupilProfile> =
        withPortalClient {
            try {
                val profile = fetchPupilProfileInternal(subdomain, pupilId)
                Result.success(profile)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
            }
        }

    private fun OkHttpClient.fetchPupilProfileInternal(subdomain: String, pupilId: String): PupilProfile {
        val safeSub = validateSubdomain(subdomain)
        val safePupilId = validatePupilId(pupilId)
        val url = "https://$safeSub.schools.by/pupil/$safePupilId"
        return executeAuthenticatedRequest(
            subdomain = safeSub,
            requestBuilder = {
                Request.Builder()
                    .url(url)
                    .withBrowserHeaders(referer = "https://$safeSub.schools.by/")
                    .build()
            }
        ) { _, html ->
            extractProfileFromDoc(Jsoup.parse(html))
        }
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
            // (?iu) below: Unicode-aware case-insensitive matching (plain IGNORE_CASE is
            // ASCII-only on the JVM, so "КЛАСС" would be missed in unit tests).
            val labeledMatch = Regex("(?iu)(?:Класс|Клас|учащ(?:ийся|аяся))[:\\s—-]*((?:1[01]|[1-9])\\s*[«\"']?[А-ЯA-ZЁІЎа-яa-zёіў][»\"']?)")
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
        val letter = match.groupValues[2].uppercase(Locale.ROOT)
        return "$num «$letter»"
    }

    private fun normalizeClassName(raw: String): String {
        return extractClassToken(raw) ?: raw.trim()
    }

    override suspend fun getDiaryContainer(
        subdomain: String,
        pupilId: String
    ): Result<DiaryContainer> = withPortalClient {
        try {
            val safeSub = validateSubdomain(subdomain)
            val safePupilId = validatePupilId(pupilId)
            val url = "https://$safeSub.schools.by/pupil/$safePupilId/dnevnik"
            val container = executeAuthenticatedRequest(
                subdomain = safeSub,
                requestBuilder = {
                    Request.Builder()
                        .url(url)
                        .withBrowserHeaders(
                            referer = "https://$safeSub.schools.by/pupil/$safePupilId",
                            isAjax = true
                        )
                        .build()
                }
            ) { finalUrl, html ->
                DiaryContainerParser.parse(html, finalUrl)
            }
            Result.success(container)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
        }
    }

    override suspend fun getDiaryWeek(
        subdomain: String,
        pupilId: String,
        quarterId: String,
        weekDate: LocalDate?
    ): Result<WeekEntry> = withPortalClient {
        try {
            val safeSub = validateSubdomain(subdomain)
            val safePupilId = validatePupilId(pupilId)
            val safeQuarter = quarterId.trim().also {
                if (!Regex("^[a-zA-Z0-9_-]{1,24}$").matches(it)) {
                    throw SecurityException("Invalid quarter id")
                }
            }
            val dateSuffix = if (weekDate != null) "/week/$weekDate" else ""
            val url = "https://$safeSub.schools.by/pupil/$safePupilId/dnevnik/quarter/$safeQuarter$dateSuffix"
            val referer = "https://$safeSub.schools.by/pupil/$safePupilId/dnevnik"
            val week = executeAuthenticatedRequest(
                subdomain = safeSub,
                requestBuilder = {
                    Request.Builder()
                        .url(url)
                        .withBrowserHeaders(referer = referer, isAjax = true)
                        .build()
                }
            ) { _, html ->
                DiaryWeekParser.parse(html)
            }
            Result.success(week)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
        }
    }

    override suspend fun getSchoolNews(subdomain: String): Result<List<NewsItem>> =
        withPortalClient {
            try {
                val safeSub = validateSubdomain(subdomain)
                val url = "https://$safeSub.schools.by/news"
                val items = executeAuthenticatedRequest(
                    subdomain = safeSub,
                    requestBuilder = {
                        Request.Builder()
                            .url(url)
                            .withBrowserHeaders(referer = "https://$safeSub.schools.by/")
                            .build()
                    }
                ) { _, html ->
                    val doc = Jsoup.parse(html)
                    val parsedItems = mutableListOf<NewsItem>()
                    val baseUrl = url.toHttpUrlOrNull()

                    doc.select(".sch_news_item, .news_item, article.news, div.news_block, .b-news-item").forEachIndexed { index, el ->
                        val titleEl = el.selectFirst(".title a, h2 a, h3 a, .news_title") ?: el.selectFirst("a[href*='/news/']")
                        val title = titleEl?.text()?.trim() ?: el.selectFirst("h2, h3")?.text()?.trim().orEmpty()
                        // Resolve relative hrefs against the news page; upgrade http to https;
                        // drop embedded credentials. External https links are kept deliberately
                        // (school news may link out), non-http(s) schemes resolve to null.
                        val link = titleEl?.attr("href")?.trim()?.takeIf { it.isNotEmpty() }?.let { href ->
                            val resolved = when {
                                href.startsWith("https://", ignoreCase = true) ||
                                    href.startsWith("http://", ignoreCase = true) -> href
                                else -> baseUrl?.resolve(href)?.toString()
                            }
                            resolved?.toHttpUrlOrNull()?.let { parsed ->
                                when {
                                    parsed.username.isNotEmpty() || parsed.password.isNotEmpty() -> null
                                    parsed.scheme.equals("http", ignoreCase = true) ->
                                        parsed.newBuilder().scheme("https").build().toString()
                                    else -> parsed.toString()
                                }
                            }
                        }
                        val date = el.selectFirst(".line_small small, .date, .news_date, time")?.text()?.trim()
                        val snippet = el.selectFirst(".text p, .text, .content, .news_text, p")?.text()?.trim().orEmpty()
                        val id = el.id().takeIf { it.isNotBlank() } ?: link?.substringAfterLast("/")?.takeIf { it.isNotBlank() } ?: "news_$index"

                        parsedItems.add(NewsItem(id = id, title = title, date = date, snippet = snippet, url = link))
                    }
                    parsedItems
                }
                Result.success(items)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
            }
        }

    override suspend fun getMessages(subdomain: String): Result<List<MessageDialog>> =
        withPortalClient {
            try {
                val safeSub = validateSubdomain(subdomain)
                val url = "https://$safeSub.schools.by/messages"
                val request = Request.Builder()
                    .url(url)
                    .withBrowserHeaders(referer = "https://$safeSub.schools.by/")
                    .build()

                for (attempt in 0..1) {
                portalCall(request).execute().use { response ->
                    if (response.code == 404) {
                        return@withPortalClient Result.success(emptyList())
                    }
                    val finalUrl = response.request.url.toString()
                    val html = response.body.string()
                    if (isCaptchaChallenge(finalUrl, html)) {
                        if (attempt == 0) {
                            warmUpClearanceCookies("https://$safeSub.schools.by/")
                            return@use
                        }
                        return@withPortalClient Result.failure(CaptchaRequiredException(resolveCaptchaUrl(safeSub, finalUrl)))
                    }
                    if (isLoginRedirect(finalUrl, html)) {
                        return@withPortalClient Result.failure(SessionExpiredException())
                    }
                    if (!response.isSuccessful) {
                        return@withPortalClient Result.failure(IOException("HTTP ${response.code} fetching messages"))
                    }
                    val doc = Jsoup.parse(html)
                    val dialogs = mutableListOf<MessageDialog>()

                    doc.select(".dialog_item, .dialog, .message_thread, tr.message_row").forEachIndexed { idx, el ->
                        val author = el.selectFirst(".author, .user, .sender_name")?.text()?.trim().orEmpty()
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

                    return@withPortalClient Result.success(dialogs)
                }
                }
                Result.failure(CaptchaRequiredException(resolveCaptchaUrl(safeSub)))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
            }
        }

    override suspend fun getDiaryLastPage(
        subdomain: String,
        pupilId: String
    ): Result<List<TermMarkItem>> = withPortalClient {
        try {
            val safeSub = validateSubdomain(subdomain)
            val safePupilId = validatePupilId(pupilId)
            val url = "https://$safeSub.schools.by/pupil/$safePupilId/dnevnik/last-page"
            val referer = "https://$safeSub.schools.by/pupil/$safePupilId/dnevnik"
            val marks = executeAuthenticatedRequest(
                subdomain = safeSub,
                requestBuilder = {
                    Request.Builder()
                        .url(url)
                        .withBrowserHeaders(referer = referer, isAjax = true)
                        .build()
                }
            ) { _, html ->
                TermMarksParser.parse(html)
            }
            Result.success(marks)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(SchoolsByTlsSupport.formatTlsError(e) ?: e)
        }
    }
}

private fun createSchoolsByHttpClient(cacheDirectory: File?): OkHttpClient {
    val trustManager = SchoolsByTlsSupport.createSchoolsByTrustManager()
    val sslContext = SchoolsByTlsSupport.createSslContext(trustManager)
    // No HTTP cache for authenticated portal HTML: Room is the offline cache, and a
    // stale HTTP response must never resurrect an old diary week. cacheDirectory is
    // accepted for API compatibility and intentionally unused.
    return OkHttpClient.Builder()
        .sslSocketFactory(sslContext.socketFactory, trustManager)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

