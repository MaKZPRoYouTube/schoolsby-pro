package by.schoolbypro.data.network

import by.schoolbypro.data.security.SessionStorage
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/**
 * CookieJar implementation that maintains cookies for schools.by and its subdomains,
 * while automatically keeping SessionStorage in sync with sessionid and csrftoken.
 */
class PersistentCookieJar(
    private val sessionStorage: SessionStorage
) : CookieJar {

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    init {
        restoreFromStorage()
    }

    fun restoreFromStorage() {
        try {
            sessionStorage.getSessionCookie()?.takeIf { it.isNotBlank() }?.let { sessionVal ->
                val cookie = Cookie.Builder()
                    .domain("schools.by")
                    .name("sessionid")
                    .value(sessionVal)
                    .path("/")
                    .build()
                saveCookie("schools.by", cookie)
            }

            sessionStorage.getCsrfToken()?.takeIf { it.isNotBlank() }?.let { csrfVal ->
                val cookie = Cookie.Builder()
                    .domain("schools.by")
                    .name("csrftoken")
                    .value(csrfVal)
                    .path("/")
                    .build()
                saveCookie("schools.by", cookie)
            }
        } catch (ignored: Exception) {}
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val currentTime = System.currentTimeMillis()
        for (cookie in cookies) {
            val domain = cookie.domain.removePrefix(".")
            saveCookie(domain, cookie)

            // Sync with encrypted session storage only if cookie is valid and not expired
            if (cookie.name == "sessionid" && cookie.value.isNotBlank() && cookie.value != "deleted" && cookie.expiresAt > currentTime) {
                sessionStorage.saveSession(
                    subdomain = sessionStorage.getSubdomain().orEmpty(),
                    pupilId = sessionStorage.getPupilId().orEmpty(),
                    pupilName = sessionStorage.getPupilName(),
                    schoolName = sessionStorage.getSchoolName(),
                    sessionCookie = cookie.value,
                    csrfToken = sessionStorage.getCsrfToken()
                )
            } else if (cookie.name == "csrftoken" && cookie.value.isNotBlank() && cookie.expiresAt > currentTime) {
                sessionStorage.saveSession(
                    subdomain = sessionStorage.getSubdomain().orEmpty(),
                    pupilId = sessionStorage.getPupilId().orEmpty(),
                    pupilName = sessionStorage.getPupilName(),
                    schoolName = sessionStorage.getSchoolName(),
                    sessionCookie = sessionStorage.getSessionCookie(),
                    csrfToken = cookie.value
                )
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val host = url.host
        val matchedCookies = mutableListOf<Cookie>()
        val currentTime = System.currentTimeMillis()

        if (cookieStore.isEmpty()) {
            restoreFromStorage()
        }

        for (list in cookieStore.values) {
            val safeList = synchronized(list) {
                list.removeAll { it.expiresAt < currentTime }
                ArrayList(list)
            }
            for (cookie in safeList) {
                if (cookie.matches(url)) {
                    matchedCookies.add(cookie)
                } else if (host.endsWith("schools.by") && cookie.domain.endsWith("schools.by")) {
                    // Cross-subdomain sharing: cookie for .schools.by or schools.by applies to any *.schools.by
                    try {
                        matchedCookies.add(
                            Cookie.Builder()
                                .name(cookie.name)
                                .value(cookie.value)
                                .domain(host)
                                .path("/")
                                .build()
                        )
                    } catch (ignored: Exception) {}
                }
            }
        }
        return matchedCookies.distinctBy { it.name }
    }

    fun updateCookiesFromWeb(url: String) {
        val cookieManager = android.webkit.CookieManager.getInstance()
        val cookieStr = cookieManager.getCookie(url).orEmpty()
        var newSessionId: String? = null
        var newCsrf: String? = null

        for (part in cookieStr.split(";")) {
            val pair = part.trim().split("=")
            if (pair.size >= 2) {
                val key = pair[0].trim()
                val value = pair[1].trim()
                val cookie = Cookie.Builder()
                    .domain("schools.by")
                    .name(key)
                    .value(value)
                    .path("/")
                    .build()
                saveCookie("schools.by", cookie)

                if (key == "sessionid") newSessionId = value
                if (key == "csrftoken") newCsrf = value
            }
        }

        if (newSessionId != null || newCsrf != null) {
            sessionStorage.saveSession(
                subdomain = sessionStorage.getSubdomain() ?: "",
                pupilId = sessionStorage.getPupilId() ?: "",
                pupilName = sessionStorage.getPupilName(),
                schoolName = sessionStorage.getSchoolName(),
                sessionCookie = newSessionId ?: sessionStorage.getSessionCookie(),
                csrfToken = newCsrf ?: sessionStorage.getCsrfToken()
            )
        }
    }

    private fun saveCookie(domain: String, cookie: Cookie) {
        val cleanDomain = domain.removePrefix(".")
        val list = cookieStore.getOrPut(cleanDomain) { mutableListOf() }
        synchronized(list) {
            list.removeAll { it.name == cookie.name && it.path == cookie.path }
            list.add(cookie)
        }
    }

    fun getCsrfToken(): String? {
        for (list in cookieStore.values) {
            val token = synchronized(list) {
                list.find { it.name == "csrftoken" }?.value
            }
            if (!token.isNullOrBlank()) return token
        }
        return sessionStorage.getCsrfToken()
    }

    fun clear() {
        cookieStore.clear()
        sessionStorage.clearSession()
        try {
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            android.webkit.CookieManager.getInstance().flush()
        } catch (ignored: Exception) {}
    }
}
