package by.schoolbypro.data.network

import android.webkit.CookieManager
import by.schoolbypro.data.security.SessionStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * `updateCookiesFromWeb` bridges the captcha WebView's cookies into OkHttp. It touches
 * `android.webkit.CookieManager`, so these tests run under Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CookieJarWebSyncTest {

    private class FakeSessionStorage : SessionStorage {
        private var sessionCookie: String? = null
        private var csrfToken: String? = null
        var failNextPersist = false
        var persistAttempts = 0
            private set
        var storedPersistedCookies: String? = null
            private set

        override val completedHomeworkKeysFlow: StateFlow<Set<String>> =
            MutableStateFlow(emptySet())
        override val unseenNewMarkKeysFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet())

        override fun saveSession(
            subdomain: String,
            pupilId: String,
            pupilName: String?,
            schoolName: String?,
            sessionCookie: String?,
            csrfToken: String?
        ) = Unit

        override fun saveCookies(sessionCookie: String?, csrfToken: String?) {
            if (!sessionCookie.isNullOrBlank()) this.sessionCookie = sessionCookie
            if (!csrfToken.isNullOrBlank()) this.csrfToken = csrfToken
        }

        override fun savePersistedCookies(serialized: String?) {
            persistAttempts++
            if (failNextPersist) {
                failNextPersist = false
                throw IllegalStateException("Simulated storage failure")
            }
            storedPersistedCookies = serialized
        }

        override fun getPersistedCookies(): String? = storedPersistedCookies

        override fun saveProfileDetails(pupilName: String?, schoolName: String?, className: String?) = Unit
        override fun getSubdomain(): String? = "gymn27minsk"
        override fun getPupilId(): String? = "1000001"
        override fun getPupilName(): String? = null
        override fun getSchoolName(): String? = null
        override fun getClassName(): String? = null
        override fun getSessionCookie(): String? = sessionCookie
        override fun getCsrfToken(): String? = csrfToken
        override fun hasSecureStorageError(): Boolean = false
        override fun isLoggedIn(): Boolean = true
        override fun setDemoMode(enabled: Boolean) = Unit
        override fun isDemoMode(): Boolean = false
        override fun clearSession() {
            sessionCookie = null
            csrfToken = null
        }

        override fun setAutoSyncEnabled(enabled: Boolean) = Unit
        override fun isAutoSyncEnabled(): Boolean = true
        override fun setSyncIntervalMinutes(minutes: Int) = Unit
        override fun getSyncIntervalMinutes(): Int = 15
        override fun setLastSyncTimestamp(timestamp: Long) = Unit
        override fun getLastSyncTimestamp(): Long = 0L
        override fun setThemeMode(mode: Int) = Unit
        override fun getThemeMode(): Int = 0
        override fun setAccentId(accentId: String) = Unit
        override fun getAccentId(): String = "AZURE"
        override fun setMarkStyleId(styleId: String) = Unit
        override fun getMarkStyleId(): String = "GLASS_SQUIRCLE"
        override fun setPowerSavingEnabled(enabled: Boolean) = Unit
        override fun isPowerSavingEnabled(): Boolean = false
        override fun setReduceTransparency(enabled: Boolean) = Unit
        override fun isReduceTransparencyEnabled(): Boolean = false
        override fun setIncreaseContrast(enabled: Boolean) = Unit
        override fun isIncreaseContrastEnabled(): Boolean = false
        override fun setGlassClarity(value: Float) = Unit
        override fun getGlassClarity(): Float = 0.5f
        override fun setLanguageCode(code: String) = Unit
        override fun getLanguageCode(): String = "ru"
        override fun getCompletedHomeworkKeys(): Set<String> = emptySet()
        override fun setHomeworkCompleted(lessonKey: String, completed: Boolean) = Unit
        override fun getUnseenNewMarkKeys(): Set<String> = emptySet()
        override fun addUnseenNewMarkKeys(keys: Collection<String>) = Unit
        override fun clearUnseenNewMarkKeys() = Unit
        override fun removeUnseenNewMarkKey(key: String) = Unit
        override fun hasAskedNotificationPermission(): Boolean = false
        override fun setNotificationPermissionAsked() = Unit
    }

    @Test
    fun `updateCookiesFromWeb imports WebView session cookies into the jar`() {
        CookieManager.getInstance()
            .setCookie("https://gymn27minsk.schools.by/captcha/", "sessionid=web-session-1")
        CookieManager.getInstance()
            .setCookie("https://gymn27minsk.schools.by/captcha/", "csrftoken=web-csrf-1")

        val storage = FakeSessionStorage()
        val jar = PersistentCookieJar(storage)
        jar.updateCookiesFromWeb("https://gymn27minsk.schools.by/captcha/")

        val sent = jar.loadForRequest("https://gymn27minsk.schools.by/pupil/1000001".toHttpUrl())
        assertTrue(sent.any { it.name == "sessionid" && it.value == "web-session-1" })
        assertTrue(sent.any { it.name == "csrftoken" && it.value == "web-csrf-1" })
        assertEquals("web-session-1", storage.getSessionCookie())
        assertEquals("web-csrf-1", storage.getCsrfToken())
    }

    @Test
    fun `updateCookiesFromWeb ignores foreign and cleartext URLs`() {
        CookieManager.getInstance().setCookie("https://evil.com/", "sessionid=evil-session")

        val storage = FakeSessionStorage()
        val jar = PersistentCookieJar(storage)
        jar.updateCookiesFromWeb("https://evil.com/steal")
        jar.updateCookiesFromWeb("http://gymn27minsk.schools.by/")

        assertNull(storage.getSessionCookie())
        assertNull(storage.getCsrfToken())
        assertTrue(jar.loadForRequest("https://evil.com/".toHttpUrl()).isEmpty())
        // Nothing was imported at all: the jar stays empty for portal hosts too.
        assertTrue(jar.loadForRequest("https://gymn27minsk.schools.by/".toHttpUrl()).isEmpty())
    }

    @Test
    fun `late response after clear does not resurrect session cookie`() {
        val storage = FakeSessionStorage()
        val jar = PersistentCookieJar(storage)
        val url = "https://schools.by/".toHttpUrl()
        val cookie = Cookie.Builder()
            .name("sessionid")
            .value("late-session")
            .domain("schools.by")
            .path("/")
            .secure()
            .build()

        // A response that was in flight during logout still reaches the jar
        // (blocking execute() is not interrupted by cancellation): it must be
        // dropped instead of writing the session cookie back to storage.
        jar.clear()
        jar.saveFromResponse(url, listOf(cookie))

        assertNull(storage.getSessionCookie())
        assertTrue(jar.loadForRequest(url).none { it.name == "sessionid" })

        // A fresh login re-opens intake, and the same cookie is accepted again.
        jar.acceptCookiesForNewLogin()
        jar.saveFromResponse(url, listOf(cookie))
        assertEquals("late-session", storage.getSessionCookie())
        assertTrue(
            jar.loadForRequest(url).any {
                it.name == "sessionid" && it.value == "late-session"
            }
        )
    }

    @Test
    @Config(sdk = [26, 35])
    fun `a late response cannot replace or read cookies from the next sign in`() {
        val storage = FakeSessionStorage()
        val jar = PersistentCookieJar(storage)
        val url = "https://schools.by/".toHttpUrl()
        val previous = checkNotNull(jar.requestCookies)
        fun cookies(value: String) = listOf("sessionid", "csrftoken").map { name ->
            Cookie.Builder().name(name).value(value).domain(url.host).path("/").secure().build()
        }
        previous.saveFromResponse(url, cookies("first"))
        jar.clear()
        jar.acceptCookiesForNewLogin()
        val current = checkNotNull(jar.requestCookies)
        current.saveFromResponse(url, cookies("second"))
        val persisted = storage.storedPersistedCookies

        previous.saveFromResponse(url, cookies("late"))
        assertTrue(previous.loadForRequest(url).isEmpty())
        assertEquals(cookies("second").toSet(), current.loadForRequest(url).toSet())
        assertEquals("second", storage.getSessionCookie())
        assertEquals("second", storage.getCsrfToken())
        assertEquals(persisted, storage.storedPersistedCookies)
    }

    @Test
    fun `a sign in interrupted while loading the form cannot submit it in the new session`() = runTest {
        val jar = PersistentCookieJar(FakeSessionStorage())
        val methods = mutableListOf<String>()
        // Every response is local. Switch sessions before the first request returns.
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            methods.add(request.method)
            if (methods.size == 1) {
                jar.clear()
                jar.acceptCookiesForNewLogin()
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body("<form></form>".toResponseBody()).build()
        }.build()
        val remote = SchoolsByRemoteDataSourceImpl(jar, client = client)
        val result = remote.login("fixture", "fixture")
        assertEquals(listOf("GET"), methods)
        assertTrue(result.exceptionOrNull() is NotAuthenticatedException)
    }

    @Test
    fun `failed cookie snapshot persistence is retried on the next save`() {
        val storage = FakeSessionStorage().apply { failNextPersist = true }
        val jar = PersistentCookieJar(storage)
        val url = "https://schools.by/".toHttpUrl()
        val cookie = Cookie.Builder()
            .name("clearance")
            .value("token")
            .domain("schools.by")
            .path("/")
            .secure()
            .build()

        jar.saveFromResponse(url, listOf(cookie))
        assertNull(storage.storedPersistedCookies)
        assertEquals(1, storage.persistAttempts)

        jar.saveFromResponse(url, listOf(cookie))

        assertEquals(2, storage.persistAttempts)
        assertTrue(storage.storedPersistedCookies?.isNotBlank() == true)
    }
}
