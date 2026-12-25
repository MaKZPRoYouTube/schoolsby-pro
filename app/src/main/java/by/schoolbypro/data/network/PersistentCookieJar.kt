package by.schoolbypro.data.network

import android.util.Log
import by.schoolbypro.data.security.SessionStorage
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * CookieJar implementation that maintains cookies (including anti-bot clearance tokens)
 * for schools.by and its subdomains, while keeping SessionStorage in sync with sessionid and csrftoken.
 */
class PersistentCookieJar(
    private val sessionStorage: SessionStorage
) : CookieJar {

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    private val persistLock = Any()

    @Volatile
    private var lastPersistedSnapshot: String? = null

    /**
     * Cookie intake gate. Blocking OkHttp `execute()` calls are not interrupted
     * by coroutine cancellation, so a response that was already in flight when
     * the user signed out (or the session expired) can still reach
     * [saveFromResponse] afterwards. [clear]/[expire] close the gate first, so
     * such a late response cannot resurrect a session cookie in the store or in
     * encrypted storage. A fresh login re-opens it via
     * [acceptCookiesForNewLogin]; the explicit captcha WebView sync in
     * [updateCookiesFromWeb] re-opens it as a deliberate user-verified action.
     * Residual window: a response from the previous account landing *after* a
     * new login re-opened the gate — the login response itself is the last
     * writer in every normal flow.
     */
    @Volatile
    private var acceptingCookies = true

    init {
        restoreFromStorage()
    }

    private fun isAllowedHost(host: String): Boolean {
        val lower = host.lowercase(Locale.ROOT)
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
        } catch (e: Exception) {
            Log.w(TAG, "Failed to restore session cookies", e)
        }

        restorePersistedCookies()
    }

    /**
     * Restores the full cookie snapshot saved by [persist]. Anti-bot clearance tokens live
     * for days, so keeping them across process death removes most captcha prompts.
     */
    private fun restorePersistedCookies() {
        val serialized = runCatching { sessionStorage.getPersistedCookies() }.getOrNull()
        if (serialized.isNullOrBlank()) return
        lastPersistedSnapshot = serialized
        val now = System.currentTimeMillis()
        serialized.lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val parts = line.split(FIELD_SEPARATOR)
            if (parts.size < 7) return@forEach
            val restored = runCatching {
                val domain = decodeField(parts[0])
                val path = decodeField(parts[1]).ifBlank { "/" }
                val name = decodeField(parts[2])
                val value = decodeField(parts[3])
                val expiresAt = parts[4].toLongOrNull() ?: Long.MAX_VALUE
                val hostOnly = parts[5] == "1"
                val httpOnly = parts[6] == "1"
                if (domain.isBlank() || name.isBlank() || value.isBlank()) return@runCatching null
                if (!isAllowedHost(domain) || expiresAt <= now) return@runCatching null
                val builder = Cookie.Builder()
                    .name(name)
                    .value(value)
                    .path(path)
                    .secure()
                    .expiresAt(expiresAt)
                if (hostOnly) builder.hostOnlyDomain(domain) else builder.domain(domain)
                if (httpOnly) builder.httpOnly()
                builder.build() to domain
            }.getOrNull() ?: return@forEach
            saveCookie(restored.second, restored.first, overwrite = false)
        }
    }

    /**
     * Stores every non-expired cookie in encrypted preferences. Cheap enough to call after
     * each response because the snapshot is only written when it actually changed.
     */
    private fun persist() {
        synchronized(persistLock) {
            val now = System.currentTimeMillis()
            val out = StringBuilder()
            var count = 0
            for ((_, list) in cookieStore) {
                val bucket = synchronized(list) { list.filter { it.expiresAt > now } }
                for (cookie in bucket) {
                    if (count >= MAX_PERSISTED_COOKIES) break
                    out.append(encodeField(cookie.domain)).append(FIELD_SEPARATOR)
                        .append(encodeField(cookie.path)).append(FIELD_SEPARATOR)
                        .append(encodeField(cookie.name)).append(FIELD_SEPARATOR)
                        .append(encodeField(cookie.value)).append(FIELD_SEPARATOR)
                        .append(cookie.expiresAt).append(FIELD_SEPARATOR)
                        .append(if (cookie.hostOnly) 1 else 0).append(FIELD_SEPARATOR)
                        .append(if (cookie.httpOnly) 1 else 0).append('\n')
                    count++
                }
            }
            val snapshot = out.toString()
            if (snapshot == lastPersistedSnapshot) return
            try {
                sessionStorage.savePersistedCookies(snapshot.takeIf { it.isNotBlank() })
                lastPersistedSnapshot = snapshot
            } catch (e: Exception) {
                Log.w(TAG, "Failed to persist portal cookies", e)
            }
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!acceptingCookies) return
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
        persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val host = url.host.lowercase(Locale.ROOT)
        if (!url.isHttps || !isAllowedHost(host)) return emptyList()
        val exactMatches = mutableListOf<Cookie>()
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
                // RFC 6265 matching only: domain (incl. host-only semantics), path, scheme, expiry.
                // Cookies never leak across subdomains by being re-scoped to the request host.
                if (cookie.matches(url)) {
                    exactMatches.add(cookie)
                }
            }
        }

        // Same name on different paths/domains are distinct cookies; keep first per identity.
        return exactMatches.distinctBy { Triple(it.name, it.domain, it.path) }
    }

    fun updateCookiesFromWeb(url: String) {
        val parsed = url.toHttpUrlOrNull() ?: return
        if (!parsed.isHttps || !isAllowedHost(parsed.host)) return
        // Explicit sync of the captcha WebView the user just verified: a
        // deliberate re-authentication action, so cookie intake re-opens here
        // even if expiry closed it earlier.
        acceptingCookies = true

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
                // CookieManager.getCookie exposes no attributes; preserve the ones we
                // already learned from Set-Cookie headers for this name/domain.
                val existing = findCookie(cookieDomain, key)
                val cookie = runCatching {
                    val builder = Cookie.Builder()
                        .domain(cookieDomain)
                        .name(key)
                        .value(value)
                        .path(existing?.path?.takeIf { it.isNotBlank() } ?: "/")
                        .secure()
                        .expiresAt(existing?.expiresAt ?: Long.MAX_VALUE)
                    if (existing?.httpOnly == true) builder.httpOnly()
                    builder.build()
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
        persist()
    }

    private fun saveCookie(domain: String, cookie: Cookie, overwrite: Boolean = true) {
        val cleanDomain = domain.removePrefix(".").lowercase(Locale.ROOT)
        // computeIfAbsent is atomic on ConcurrentHashMap; getOrPut could lose a bucket.
        val list = cookieStore.computeIfAbsent(cleanDomain) { mutableListOf() }
        synchronized(list) {
            val existing = list.any { it.name == cookie.name && it.path == cookie.path }
            if (existing && !overwrite) return
            list.removeAll { it.name == cookie.name && it.path == cookie.path }
            // Keep latest cookie at front so prioritization preserves newest value
            list.add(0, cookie)
        }
    }

    private fun findCookie(domain: String, name: String): Cookie? {
        val cleanDomain = domain.removePrefix(".").lowercase(Locale.ROOT)
        val list = cookieStore[cleanDomain] ?: return null
        return synchronized(list) { list.firstOrNull { it.name == name } }
    }

    private fun removeCookie(domain: String, name: String, path: String) {
        val cleanDomain = domain.removePrefix(".").lowercase(Locale.ROOT)
        val list = cookieStore[cleanDomain] ?: return
        synchronized(list) {
            list.removeAll { it.name == name && it.path == path }
        }
    }

    private fun encodeField(value: String): String =
        Base64.getUrlEncoder().withoutPadding()
            .encodeToString(value.toByteArray(StandardCharsets.UTF_8))

    private fun decodeField(value: String): String =
        String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)

    fun getCsrfToken(): String? {
        for (list in cookieStore.values) {
            val token = synchronized(list) {
                list.find { it.name == "csrftoken" }?.value
            }
            if (!token.isNullOrBlank()) return token
        }
        return sessionStorage.getCsrfToken()
    }

    /** Re-opens cookie intake for a fresh credential login; see [acceptingCookies]. */
    fun acceptCookiesForNewLogin() {
        acceptingCookies = true
    }

    fun clear() {
        // Close the gate before touching storage so a response landing during
        // the clear cannot write a cookie back after the wipe.
        acceptingCookies = false
        sessionStorage.clearSession()
        expire()
    }

    /** Forgets cookies only; unlike [clear] it leaves the stored account untouched. */
    fun expire() {
        acceptingCookies = false
        cookieStore.clear()
        lastPersistedSnapshot = null
        runCatching {
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            android.webkit.CookieManager.getInstance().flush()
        }
    }

    private companion object {
        const val TAG = "PersistentCookieJar"
        const val FIELD_SEPARATOR = '|'
        const val MAX_PERSISTED_COOKIES = 96
    }
}
