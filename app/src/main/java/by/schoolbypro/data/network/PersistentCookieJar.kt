package by.schoolbypro.data.network

import by.schoolbypro.data.security.SessionStorage
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * CookieJar implementation that maintains cookies (including anti-bot clearance tokens)
 * for schools.by and its subdomains, while keeping SessionStorage in sync with sessionid and csrftoken.
 */
class PersistentCookieJar(
    private val sessionStorage: SessionStorage
) : CookieJar {

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    init {
        restoreFromStorage()
    }

    private fun isAllowedHost(host: String): Boolean {
        val lower = host.lowercase()
        return lower == "schools.by" || lower.endsWith(".schools.by")
    }

    fun restoreFromStorage() {
        try {
            sessionStorage.getSessionCookie()?.takeIf { it.isNotBlank() }?.let { sessionVal ->
                val cookie = Cookie.Builder()
                    .domain("schools.by")
                    .name("sessionid")
                    .value(sessionVal)
                    .path("/")
                    .secure()
                    .build()
                saveCookie("schools.by", cookie, overwrite = false)
            }

            sessionStorage.getCsrfToken()?.takeIf { it.isNotBlank() }?.let { csrfVal ->
                val cookie = Cookie.Builder()
                    .domain("schools.by")
                    .name("csrftoken")
                    .value(csrfVal)
                    .path("/")
                    .secure()
                    .build()
                saveCookie("schools.by", cookie, overwrite = false)
            }
        } catch (_: Exception) {}
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!url.isHttps || !isAllowedHost(url.host)) return
        val currentTime = System.currentTimeMillis()
        var newSessionId: String? = null
        var newCsrf: String? = null

        for (cookie in cookies) {
            val domain = cookie.domain.removePrefix(".")
            if (!isAllowedHost(domain)) continue

            val isDeleted = cookie.value.isBlank() ||
                cookie.value.equals("deleted", ignoreCase = true) ||
                cookie.expiresAt <= currentTime

            if (isDeleted) {
                removeCookie(domain, cookie.name, cookie.path)
                continue
            }

            saveCookie(domain, cookie, overwrite = true)

            if (cookie.name == "sessionid") {
                newSessionId = cookie.value
            } else if (cookie.name == "csrftoken") {
                newCsrf = cookie.value
            }
        }

        if (newSessionId != null || newCsrf != null) {
            sessionStorage.saveCookies(
                sessionCookie = newSessionId,
                csrfToken = newCsrf
            )
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val host = url.host.lowercase()
        if (!url.isHttps || !isAllowedHost(host)) return emptyList()
        val exactMatches = mutableListOf<Cookie>()
        val fallbackMatches = mutableListOf<Cookie>()
        val currentTime = System.currentTimeMillis()

        if (cookieStore.isEmpty()) {
            restoreFromStorage()
        }

        // Process exact host bucket first, then root schools.by, then any sibling buckets
        val orderedBuckets = cookieStore.entries.sortedBy { (domain, _) ->
            when {
                domain.equals(host, ignoreCase = true) -> 0
                domain.equals("schools.by", ignoreCase = true) -> 1
                else -> 2
            }
        }

        for ((_, list) in orderedBuckets) {
            val safeList = synchronized(list) {
                list.removeAll { it.expiresAt < currentTime }
                ArrayList(list)
            }
            for (cookie in safeList) {
                if (cookie.matches(url)) {
                    exactMatches.add(cookie)
                } else if (isAllowedHost(host) && isAllowedHost(cookie.domain)) {
                    // Cross-subdomain sharing: cookie from schools.by or *.schools.by applies across portal
                    try {
                        fallbackMatches.add(
                            Cookie.Builder()
                                .name(cookie.name)
                                .value(cookie.value)
                                .domain(host)
                                .path("/")
                                .secure()
                                .build()
                        )
                    } catch (_: Exception) {}
                }
            }
        }

        // Exact host matches and root-domain matches win over cross-subdomain copies; distinct keeps first
        return (exactMatches + fallbackMatches).distinctBy { it.name }
    }

    fun updateCookiesFromWeb(url: String) {
        val parsed = url.toHttpUrlOrNull() ?: return
        if (!parsed.isHttps || !isAllowedHost(parsed.host)) return

        val cookieManager = runCatching { android.webkit.CookieManager.getInstance() }.getOrNull() ?: return
        val urlsToRead = linkedSetOf(
            parsed.toString(),
            "https://${parsed.host}/",
            "https://schools.by/"
        )

        var newSessionId: String? = null
        var newCsrf: String? = null

        for (targetUrl in urlsToRead) {
            val targetHost = targetUrl.toHttpUrlOrNull()?.host ?: continue
            val cookieStr = cookieManager.getCookie(targetUrl).orEmpty()
            for (part in cookieStr.split(";")) {
                val pair = part.trim().split("=", limit = 2)
                if (pair.size != 2) continue
                val key = pair[0].trim()
                val value = pair[1].trim()
                if (key.isBlank() || value.isBlank() || value.equals("deleted", ignoreCase = true)) continue

                val cookieDomain = if (key == "sessionid" || key == "csrftoken") "schools.by" else targetHost
                val cookie = runCatching {
                    Cookie.Builder()
                        .domain(cookieDomain)
                        .name(key)
                        .value(value)
                        .path("/")
                        .secure()
                        .build()
                }.getOrNull() ?: continue

                saveCookie(cookieDomain, cookie, overwrite = true)
                if (key == "sessionid") newSessionId = value
                if (key == "csrftoken") newCsrf = value
            }
        }

        if (newSessionId != null || newCsrf != null) {
            sessionStorage.saveCookies(
                sessionCookie = newSessionId,
                csrfToken = newCsrf
            )
        }
    }

    private fun saveCookie(domain: String, cookie: Cookie, overwrite: Boolean = true) {
        val cleanDomain = domain.removePrefix(".").lowercase()
        val list = cookieStore.getOrPut(cleanDomain) { mutableListOf() }
        synchronized(list) {
            val existing = list.any { it.name == cookie.name && it.path == cookie.path }
            if (existing && !overwrite) return
            list.removeAll { it.name == cookie.name && it.path == cookie.path }
            // Keep latest cookie at front so prioritization preserves newest value
            list.add(0, cookie)
        }
    }

    private fun removeCookie(domain: String, name: String, path: String) {
        val cleanDomain = domain.removePrefix(".").lowercase()
        val list = cookieStore[cleanDomain] ?: return
        synchronized(list) {
            list.removeAll { it.name == name && it.path == path }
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
        runCatching {
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            android.webkit.CookieManager.getInstance().flush()
        }
    }
}
