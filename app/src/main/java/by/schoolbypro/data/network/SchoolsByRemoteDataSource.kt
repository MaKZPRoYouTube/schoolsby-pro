package by.schoolbypro.data.network

import by.schoolbypro.data.model.DiaryContainer
import by.schoolbypro.data.model.LoginResult
import by.schoolbypro.data.model.MessageDialog
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.WeekEntry
import by.schoolbypro.data.parser.DiaryContainerParser
import by.schoolbypro.data.parser.DiaryWeekParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

interface SchoolsByRemoteDataSource {
    suspend fun login(username: String, password: String): Result<LoginResult>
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
        private val PUPIL_URL_REGEX = Regex("https?://([a-zA-Z0-9_\\-]+)\\.schools\\.by/pupil/(\\d+)")
        private val PUPIL_HREF_REGEX = Regex("/pupil/(\\d+)")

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
                // Step 1: GET login page to obtain initial CSRF token and hidden form fields
                val getLoginRequest = Request.Builder()
                    .url("$BASE_URL/login")
                    .header("User-Agent", USER_AGENT)
                    .build()

                val getLoginResponse = client.newCall(getLoginRequest).execute()
                val loginHtml = getLoginResponse.body?.string().orEmpty()
                getLoginResponse.close()

                val doc = Jsoup.parse(loginHtml)

                // Step 2: Build POST body with all hidden inputs (including csrf and anti-bot fields)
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

                val postRequest = Request.Builder()
                    .url("$BASE_URL/login")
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

                android.util.Log.d("SchoolsByAuth", "Login response URL: $responseUrl, status: $statusCode")

                if (responseUrl.contains("/captcha/") || responseBody.contains("captcha_response") || responseBody.contains("captcha_wrapper")) {
                    android.util.Log.w("SchoolsByAuth", "Captcha required during login")
                    return@withContext Result.failure(IOException("schools.by запросил капчу (проверку на человека)"))
                }

                // 1. Direct match on final response URL
                val directMatch = PUPIL_URL_REGEX.find(responseUrl)
                var subdomain = directMatch?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
                var pupilId = directMatch?.groupValues?.get(2)?.takeIf { it.isNotBlank() }

                val responseDoc = Jsoup.parse(responseBody)

                // 2. Search for any full URL matching https://<subdomain>.schools.by/pupil/<id> anywhere in body
                if (subdomain == null || pupilId == null) {
                    val bodyMatch = PUPIL_URL_REGEX.find(responseBody)
                    if (bodyMatch != null) {
                        subdomain = bodyMatch.groupValues[1].takeIf { it.isNotBlank() }
                        pupilId = bodyMatch.groupValues[2].takeIf { it.isNotBlank() }
                    }
                }

                // 3. Search for any <a> tag with href containing /pupil/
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

                // 4. If we found pupilId but not subdomain, find subdomain from school links or base
                if (subdomain == null) {
                    val schoolLink = responseDoc.select("a[href*=.schools.by]").map { it.attr("href") }
                        .firstOrNull { it.contains(".schools.by") && !it.contains("://schools.by") }
                    if (schoolLink != null) {
                        val subMatch = Regex("https?://([a-zA-Z0-9_\\-]+)\\.schools\\.by").find(schoolLink)
                        subdomain = subMatch?.groupValues?.get(1)
                    }
                }

                // 5. If responseUrl is on a subdomain (e.g. gymn27minsk.schools.by)
                if (subdomain == null) {
                    val host = response.request.url.host
                    if (host.endsWith(".schools.by") && host != "schools.by") {
                        subdomain = host.removeSuffix(".schools.by")
                    }
                }

                android.util.Log.d("SchoolsByAuth", "Extracted profile: subdomain=$subdomain, pupilId=$pupilId")

                if (subdomain.isNullOrBlank() || pupilId.isNullOrBlank()) {
                    // Check for invalid password error message in HTML
                    val errorMsg = responseDoc.select(".errorlist, .alert-danger, .error_msg").text()
                    if (errorMsg.isNotBlank()) {
                        return@withContext Result.failure(IOException("Ошибка авторизации: $errorMsg"))
                    }
                    android.util.Log.e("SchoolsByAuth", "Failed to extract pupil. Response title: ${responseDoc.title()}, URL: $responseUrl")
                    return@withContext Result.failure(IOException("Не удалось обнаружить профиль учащегося после входа"))
                }

                val pupilName = responseDoc.select(".profile_name, .user_name, .fio, h1").firstOrNull()?.text()?.trim()
                val schoolName = responseDoc.select(".school_name, .site_title").firstOrNull()?.text()?.trim()

                Result.success(
                    LoginResult(
                        subdomain = subdomain,
                        pupilId = pupilId,
                        pupilName = pupilName,
                        schoolName = schoolName
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override suspend fun getDiaryContainer(
        subdomain: String,
        pupilId: String
    ): Result<DiaryContainer> = withContext(Dispatchers.IO) {
        try {
            val url = "https://$subdomain.schools.by/pupil/$pupilId/dnevnik"
            val request = Request.Builder()
                .url(url)
                .withBrowserHeaders(referer = "https://$subdomain.schools.by/pupil/$pupilId")
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "text/html, */*")
                .build()

            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                android.util.Log.d("SchoolsByDiary", "getDiaryContainer response URL: $finalUrl, code: ${response.code}")

                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("HTTP error ${response.code} fetching diary container"))
                }
                val html = response.body?.string().orEmpty()
                if (finalUrl.contains("/captcha/")) {
                    android.util.Log.w("SchoolsByDiary", "Captcha detected on schools.by")
                    return@withContext Result.failure(IOException("schools.by запросил капчу (проверку на человека)"))
                }
                val container = DiaryContainerParser.parse(html, finalUrl)
                val currentTab = container.quarters.find { it.isCurrent }
                android.util.Log.d("SchoolsByDiary", "Parsed quarters: ${container.quarters.size}, current: ${currentTab?.label} (id=${currentTab?.id})")
                Result.success(container)
            }
        } catch (e: Exception) {
            android.util.Log.e("SchoolsByDiary", "Error in getDiaryContainer: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun getDiaryWeek(
        subdomain: String,
        pupilId: String,
        quarterId: String,
        weekDate: LocalDate?
    ): Result<WeekEntry> = withContext(Dispatchers.IO) {
        try {
            val dateSuffix = if (weekDate != null) "/week/$weekDate" else ""
            val url = "https://$subdomain.schools.by/pupil/$pupilId/dnevnik/quarter/$quarterId$dateSuffix"
            val referer = "https://$subdomain.schools.by/pupil/$pupilId/dnevnik"
            val request = Request.Builder()
                .url(url)
                .withBrowserHeaders(referer = referer)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "text/html, */*")
                .build()

            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                android.util.Log.d("SchoolsByDiary", "getDiaryWeek response URL: $finalUrl, code: ${response.code}")

                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("HTTP error ${response.code} fetching diary week"))
                }
                val html = response.body?.string().orEmpty()
                if (finalUrl.contains("/captcha/")) {
                    android.util.Log.w("SchoolsByDiary", "Captcha detected on diary week")
                    return@withContext Result.failure(IOException("schools.by запросил капчу"))
                }
                val week = DiaryWeekParser.parse(html)
                android.util.Log.d("SchoolsByDiary", "Parsed days: ${week.days.size}")
                Result.success(week)
            }
        } catch (e: Exception) {
            android.util.Log.e("SchoolsByDiary", "Error in getDiaryWeek: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun getSchoolNews(subdomain: String): Result<List<NewsItem>> =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://$subdomain.schools.by/news"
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

                    // .sch_news_item is the official schools.by news element class
                    doc.select(".sch_news_item, .news_item, article.news, div.news_block, .b-news-item").forEachIndexed { index, el ->
                        val titleEl = el.selectFirst(".title a, h2 a, h3 a, .news_title") ?: el.selectFirst("a[href*='/news/']")
                        val title = titleEl?.text()?.trim() ?: el.selectFirst("h2, h3")?.text()?.trim() ?: "Новость"
                        val link = titleEl?.attr("href")?.let {
                            if (it.startsWith("http")) it else "https://$subdomain.schools.by$it"
                        }
                        val date = el.selectFirst(".line_small small, .date, .news_date, time")?.text()?.trim()
                        val snippet = el.selectFirst(".text p, .text, .content, .news_text, p")?.text()?.trim().orEmpty()
                        val id = el.id().takeIf { it.isNotBlank() } ?: link?.substringAfterLast("/")?.takeIf { it.isNotBlank() } ?: "news_$index"

                        items.add(NewsItem(id = id, title = title, date = date, snippet = snippet, url = link))
                    }

                    Result.success(items)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override suspend fun getMessages(subdomain: String): Result<List<MessageDialog>> =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://$subdomain.schools.by/messages"
                val request = Request.Builder()
                    .url(url)
                    .withBrowserHeaders()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.code == 404) {
                        // Unpaid accounts or schools without active message forum return 404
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
                Result.failure(e)
            }
        }

    override suspend fun getDiaryLastPage(
        subdomain: String,
        pupilId: String
    ): Result<List<by.schoolbypro.data.model.TermMarkItem>> = withContext(Dispatchers.IO) {
        try {
            val url = "https://$subdomain.schools.by/pupil/$pupilId/dnevnik/last-page"
            val referer = "https://$subdomain.schools.by/pupil/$pupilId/dnevnik"
            val request = Request.Builder()
                .url(url)
                .withBrowserHeaders(referer = referer)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "text/html, */*")
                .build()

            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                android.util.Log.d("SchoolsByDiary", "getDiaryLastPage response URL: $finalUrl, code: ${response.code}")
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("HTTP ${response.code} fetching last page"))
                }
                val html = response.body?.string().orEmpty()
                val marks = by.schoolbypro.data.parser.TermMarksParser.parse(html)
                android.util.Log.d("SchoolsByDiary", "Parsed term marks: ${marks.size}")
                Result.success(marks)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}


private fun createSchoolsByHttpClient(cookieJar: PersistentCookieJar): OkHttpClient {
    val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    })

    val sslContext = SSLContext.getInstance("TLS")
    sslContext.init(null, trustAllCerts, SecureRandom())

    return OkHttpClient.Builder()
        .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
        .hostnameVerifier { hostname, _ ->
            hostname.endsWith("schools.by") || hostname == "schools.by"
        }
        .cookieJar(cookieJar)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

