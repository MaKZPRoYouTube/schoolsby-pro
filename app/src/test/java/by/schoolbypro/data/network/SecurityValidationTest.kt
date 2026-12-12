package by.schoolbypro.data.network

import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.ui.components.sanitizeHttpUrl
import by.schoolbypro.ui.components.sanitizeSchoolsByHttpsUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityValidationTest {

    @Test
    fun `validateSubdomain accepts valid school slugs and blocks traversal or host injection`() {
        assertEquals("gymn1-minsk", SchoolsByRemoteDataSourceImpl.validateSubdomain(" gymn1-minsk "))
        assertEquals("sch42", SchoolsByRemoteDataSourceImpl.validateSubdomain("sch42"))

        assertThrows(SecurityException::class.java) {
            SchoolsByRemoteDataSourceImpl.validateSubdomain("evil.com#@")
        }
        assertThrows(SecurityException::class.java) {
            SchoolsByRemoteDataSourceImpl.validateSubdomain("../admin")
        }
        assertThrows(SecurityException::class.java) {
            SchoolsByRemoteDataSourceImpl.validateSubdomain("")
        }
    }

    @Test
    fun `validatePupilId accepts digits and rejects path traversal`() {
        assertEquals("987654", SchoolsByRemoteDataSourceImpl.validatePupilId(" 987654 "))

        assertThrows(SecurityException::class.java) {
            SchoolsByRemoteDataSourceImpl.validatePupilId("123/../../etc")
        }
        assertThrows(SecurityException::class.java) {
            SchoolsByRemoteDataSourceImpl.validatePupilId("abc")
        }
    }

    @Test
    fun `resolveSafeLoginPostUrl blocks external phishing action and enforces HTTPS schools by`() {
        assertEquals(
            "https://schools.by/login",
            SchoolsByRemoteDataSourceImpl.resolveSafeLoginPostUrl("https://evil.com/steal")
        )
        assertEquals(
            "https://schools.by/login",
            SchoolsByRemoteDataSourceImpl.resolveSafeLoginPostUrl("https://schools.by.evil.com/login")
        )
        assertEquals(
            "https://schools.by/login",
            SchoolsByRemoteDataSourceImpl.resolveSafeLoginPostUrl("javascript:alert(1)")
        )
        assertEquals(
            "https://schools.by/login",
            SchoolsByRemoteDataSourceImpl.resolveSafeLoginPostUrl("http://schools.by/login")
        )
        assertEquals(
            "https://minsk.schools.by/login",
            SchoolsByRemoteDataSourceImpl.resolveSafeLoginPostUrl("https://minsk.schools.by/login")
        )
        assertEquals(
            "https://schools.by/login/auth",
            SchoolsByRemoteDataSourceImpl.resolveSafeLoginPostUrl("/login/auth")
        )
    }

    @Test
    fun `sanitizeHttpUrl blocks dangerous schemes and enforces https when requested`() {
        assertNull(sanitizeHttpUrl("javascript:alert(1)"))
        assertNull(sanitizeHttpUrl("file:///etc/passwd"))
        assertNull(sanitizeHttpUrl("content://media/external/images/1"))
        assertNull(sanitizeHttpUrl("intent://scan/#Intent;end"))
        assertNull(sanitizeHttpUrl("data:text/html,<script>alert(1)</script>"))
        assertNull(sanitizeHttpUrl("https://schools.by/news\nSet-Cookie: a=b"))
        assertNull(sanitizeHttpUrl("   "))

        assertEquals(
            "https://schools.by/news/1",
            sanitizeHttpUrl("http://schools.by/news/1", requireHttps = true)
        )
        assertEquals(
            "http://schools.by/news/1",
            sanitizeHttpUrl("http://schools.by/news/1", requireHttps = false)
        )
        assertEquals(
            "https://schools.by:8443/news",
            sanitizeHttpUrl("schools.by:8443/news", requireHttps = true)
        )
    }

    @Test
    fun `sanitizeSchoolsByHttpsUrl confines captcha navigation to HTTPS schools by domain`() {
        assertEquals(
            "https://schools.by/captcha/",
            sanitizeSchoolsByHttpsUrl("https://schools.by/captcha/")
        )
        assertEquals(
            "https://gymn1.schools.by/captcha/",
            sanitizeSchoolsByHttpsUrl("http://gymn1.schools.by/captcha/")
        )

        assertNull(sanitizeSchoolsByHttpsUrl("https://evil.com/captcha/"))
        assertNull(sanitizeSchoolsByHttpsUrl("https://schools.by.attacker.org/captcha/"))
        assertNull(sanitizeSchoolsByHttpsUrl("javascript:alert(1)"))
        assertNull(sanitizeSchoolsByHttpsUrl("file:///etc/passwd"))
    }

    @Test
    fun `cookieJar only sends secure cookies to HTTPS schools by hosts`() {
        val fakeStorage = FakeSessionStorage(
            sessionCookie = "secret-session-123",
            csrfToken = "csrf-456"
        )
        val jar = PersistentCookieJar(fakeStorage)

        // Never send cookies over cleartext HTTP or to external domains
        assertTrue(jar.loadForRequest("http://schools.by/login".toHttpUrl()).isEmpty())
        assertTrue(jar.loadForRequest("https://evil.com/steal".toHttpUrl()).isEmpty())
        assertTrue(jar.loadForRequest("https://schools.by.evil.com/steal".toHttpUrl()).isEmpty())

        // Send cookies marked Secure to HTTPS schools.by subdomains
        val subdomainCookies = jar.loadForRequest("https://minsk.schools.by/pupil/1".toHttpUrl())
        assertEquals(2, subdomainCookies.size)
        assertTrue(subdomainCookies.all { it.secure })
        assertFalse(subdomainCookies.any { it.value.isBlank() })
    }

    private class FakeSessionStorage(
        private var sessionCookie: String?,
        private var csrfToken: String?
    ) : SessionStorage {
        override fun saveSession(
            subdomain: String,
            pupilId: String,
            pupilName: String?,
            schoolName: String?,
            sessionCookie: String?,
            csrfToken: String?
        ) {
            if (sessionCookie != null) this.sessionCookie = sessionCookie
            if (csrfToken != null) this.csrfToken = csrfToken
        }

        override fun saveProfileDetails(pupilName: String?, schoolName: String?, className: String?) = Unit
        override fun getSubdomain(): String? = "minsk"
        override fun getPupilId(): String? = "1"
        override fun getPupilName(): String? = null
        override fun getSchoolName(): String? = null
        override fun getClassName(): String? = null
        override fun getSessionCookie(): String? = sessionCookie
        override fun getCsrfToken(): String? = csrfToken
        override fun isLoggedIn(): Boolean = true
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
        override fun setLanguageCode(code: String) = Unit
        override fun getLanguageCode(): String = "ru"
        override fun getCompletedHomeworkKeys(): Set<String> = emptySet()
        override fun setHomeworkCompleted(lessonKey: String, completed: Boolean) = Unit
        override fun getUnseenNewMarkKeys(): Set<String> = emptySet()
        override fun addUnseenNewMarkKeys(keys: Collection<String>) = Unit
        override fun clearUnseenNewMarkKeys() = Unit
        override fun removeUnseenNewMarkKey(key: String) = Unit
    }
}
