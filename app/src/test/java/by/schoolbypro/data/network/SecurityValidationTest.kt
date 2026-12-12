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

    @Test
    fun `parseAiaExtensionBytes extracts only id-ad-caIssuers URIs and ignores malformed input`() {
        val ocspOid = byteArrayOf(0x06, 0x08, 0x2B, 0x06, 0x01, 0x05, 0x05, 0x07, 0x30, 0x01)
        val ocspUri = "http://ocsp.example.com".toByteArray(Charsets.US_ASCII)
        val ocspDesc = derTlv(0x30, ocspOid + derTlv(0x86, ocspUri))

        val caIssuersOid = byteArrayOf(0x06, 0x08, 0x2B, 0x06, 0x01, 0x05, 0x05, 0x07, 0x30, 0x02)
        val caUri = "http://crt.sectigo.com/SectigoRSA.crt".toByteArray(Charsets.US_ASCII)
        val caDesc = derTlv(0x30, caIssuersOid + derTlv(0x86, caUri))

        val aiaExtDer = derTlv(0x04, derTlv(0x30, ocspDesc + caDesc))
        assertEquals(
            listOf("http://crt.sectigo.com/SectigoRSA.crt"),
            SchoolsByTlsSupport.parseAiaExtensionBytes(aiaExtDer)
        )
        assertTrue(SchoolsByTlsSupport.parseAiaExtensionBytes(byteArrayOf(0x04, 0x7F, 0x01)).isEmpty())
    }

    @Test
    fun `isSafeAiaUrl and isPublicRoutableAddress block SSRF targets`() {
        assertTrue(SchoolsByTlsSupport.isSafeAiaUrl("http://r10.i.lencr.org/"))
        assertTrue(SchoolsByTlsSupport.isSafeAiaUrl("https://crt.sectigo.com/ca.crt"))

        assertFalse(SchoolsByTlsSupport.isSafeAiaUrl("file:///etc/passwd"))
        assertFalse(SchoolsByTlsSupport.isSafeAiaUrl("http://localhost/ca.crt"))
        assertFalse(SchoolsByTlsSupport.isSafeAiaUrl("http://127.0.0.1/ca.crt"))
        assertFalse(SchoolsByTlsSupport.isSafeAiaUrl("http://169.254.169.254/latest/meta-data"))
        assertFalse(SchoolsByTlsSupport.isSafeAiaUrl("http://crt.sectigo.com:8080/ca.crt"))
        assertFalse(SchoolsByTlsSupport.isSafeAiaUrl("http://user:pass@crt.sectigo.com/ca.crt"))
        assertFalse(SchoolsByTlsSupport.isSafeAiaUrl("http://internal.local/ca.crt"))

        assertFalse(SchoolsByTlsSupport.isPublicRoutableAddress(java.net.InetAddress.getByName("127.0.0.1")))
        assertFalse(SchoolsByTlsSupport.isPublicRoutableAddress(java.net.InetAddress.getByName("10.0.0.5")))
        assertFalse(SchoolsByTlsSupport.isPublicRoutableAddress(java.net.InetAddress.getByName("172.16.0.1")))
        assertFalse(SchoolsByTlsSupport.isPublicRoutableAddress(java.net.InetAddress.getByName("192.168.1.1")))
        assertFalse(SchoolsByTlsSupport.isPublicRoutableAddress(java.net.InetAddress.getByName("169.254.169.254")))
        assertFalse(SchoolsByTlsSupport.isPublicRoutableAddress(java.net.InetAddress.getByName("::1")))
        assertFalse(SchoolsByTlsSupport.isPublicRoutableAddress(java.net.InetAddress.getByName("fc00::1")))
        assertTrue(SchoolsByTlsSupport.isPublicRoutableAddress(java.net.InetAddress.getByName("8.8.8.8")))
    }

    @Test
    fun `extractHttpBody decodes plain and chunked responses and rejects errors`() {
        val plain = "HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\nCERT".toByteArray(Charsets.ISO_8859_1)
        assertEquals("CERT", String(SchoolsByTlsSupport.extractHttpBody(plain)!!, Charsets.ISO_8859_1))

        val chunked = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n4\r\nCERT\r\n0\r\n\r\n"
            .toByteArray(Charsets.ISO_8859_1)
        assertEquals("CERT", String(SchoolsByTlsSupport.extractHttpBody(chunked)!!, Charsets.ISO_8859_1))

        val notFound = "HTTP/1.1 404 Not Found\r\n\r\nNope".toByteArray(Charsets.ISO_8859_1)
        assertNull(SchoolsByTlsSupport.extractHttpBody(notFound))
    }

    @Test
    fun `SchoolsByTrustManager resolves missing AIA intermediate for schools by but still rejects untrusted chains`() {
        val caIssuersDer = derTlv(
            0x04,
            derTlv(
                0x30,
                derTlv(
                    0x30,
                    byteArrayOf(0x06, 0x08, 0x2B, 0x06, 0x01, 0x05, 0x05, 0x07, 0x30, 0x02) +
                        derTlv(0x86, "http://ca.example.org/intermediate.crt".toByteArray(Charsets.US_ASCII))
                )
            )
        )
        val leafCert = FakeX509Certificate(byteArrayOf(1), aiaExtension = caIssuersDer)
        val intermediateCert = FakeX509Certificate(byteArrayOf(2), aiaExtension = null)

        var fetcherCalls = 0
        val strictDelegate = object : javax.net.ssl.X509ExtendedTrustManager() {
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) = Unit
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, socket: java.net.Socket?) = Unit
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, engine: javax.net.ssl.SSLEngine?) = Unit
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) {
                if (chain == null || chain.size < 2 || !chain[1].encoded.contentEquals(intermediateCert.encoded)) {
                    throw java.security.cert.CertificateException(
                        "Chain validation failed",
                        java.security.cert.CertPathValidatorException("Trust anchor for certification path not found.")
                    )
                }
            }
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, socket: java.net.Socket?) {
                checkServerTrusted(chain, authType)
            }
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, engine: javax.net.ssl.SSLEngine?) {
                checkServerTrusted(chain, authType)
            }
        }

        val manager = SchoolsByTlsSupport.SchoolsByTrustManager(
            delegate = strictDelegate,
            intermediateFetcher = { url ->
                fetcherCalls++
                if (url == "http://ca.example.org/intermediate.crt") listOf(intermediateCert) else emptyList()
            }
        )

        // Succeeds for schools.by when intermediate is fetched and accepted by strict delegate
        val verified = manager.checkServerTrusted(arrayOf(leafCert), "RSA", "minsk.schools.by")
        assertEquals(2, verified.size)
        assertEquals(1, fetcherCalls)

        // Does not attempt AIA for unrelated host
        assertThrows(java.security.cert.CertificateException::class.java) {
            manager.checkServerTrusted(arrayOf(leafCert), "RSA", "evil.com")
        }
        assertEquals(1, fetcherCalls)

        // Still rejects when strict delegate rejects even after AIA fetch
        val rejectingManager = SchoolsByTlsSupport.SchoolsByTrustManager(
            delegate = strictDelegate,
            intermediateFetcher = { listOf(FakeX509Certificate(byteArrayOf(99), null)) }
        )
        assertThrows(java.security.cert.CertificateException::class.java) {
            rejectingManager.checkServerTrusted(arrayOf(leafCert), "RSA", "schools.by")
        }
    }

    @Test
    fun `formatTlsError maps certificate exceptions to readable messages`() {
        val certPathErr = java.security.cert.CertPathValidatorException("Trust anchor for certification path not found.")
        val mapped = SchoolsByTlsSupport.formatTlsError(javax.net.ssl.SSLHandshakeException("Handshake failed").apply { initCause(certPathErr) })
        assertTrue(mapped != null && mapped.message!!.contains("SSL"))

        val expired = SchoolsByTlsSupport.formatTlsError(java.security.cert.CertificateExpiredException("expired"))
        assertTrue(expired != null && expired.message!!.contains("дату и время"))

        assertNull(SchoolsByTlsSupport.formatTlsError(java.io.IOException("timeout")))
    }

    private fun derTlv(tag: Int, content: ByteArray): ByteArray {
        val lenBytes = if (content.size < 0x80) {
            byteArrayOf(content.size.toByte())
        } else {
            byteArrayOf(0x81.toByte(), content.size.toByte())
        }
        return byteArrayOf(tag.toByte()) + lenBytes + content
    }

    private class FakeX509Certificate(
        private val rawEncoded: ByteArray,
        private val aiaExtension: ByteArray?
    ) : java.security.cert.X509Certificate() {
        override fun getEncoded(): ByteArray = rawEncoded
        override fun getExtensionValue(oid: String?): ByteArray? =
            if (oid == "1.3.6.1.5.5.7.1.1") aiaExtension else null
        override fun hasUnsupportedCriticalExtension(): Boolean = false
        override fun getCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
        override fun getNonCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
        override fun checkValidity() = Unit
        override fun checkValidity(date: java.util.Date?) = Unit
        override fun getVersion(): Int = 3
        override fun getSerialNumber(): java.math.BigInteger = java.math.BigInteger.ONE
        override fun getIssuerDN(): java.security.Principal = javax.security.auth.x500.X500Principal("CN=CA")
        override fun getSubjectDN(): java.security.Principal = javax.security.auth.x500.X500Principal("CN=schools.by")
        override fun getNotBefore(): java.util.Date = java.util.Date(0)
        override fun getNotAfter(): java.util.Date = java.util.Date(Long.MAX_VALUE)
        override fun getTBSCertificate(): ByteArray = rawEncoded
        override fun getSignature(): ByteArray = byteArrayOf(0)
        override fun getSigAlgName(): String = "SHA256withRSA"
        override fun getSigAlgOID(): String = "1.2.840.113549.1.1.11"
        override fun getSigAlgParams(): ByteArray? = null
        override fun getIssuerUniqueID(): BooleanArray? = null
        override fun getSubjectUniqueID(): BooleanArray? = null
        override fun getKeyUsage(): BooleanArray? = null
        override fun getBasicConstraints(): Int = if (aiaExtension == null) 0 else -1
        override fun verify(key: java.security.PublicKey?) = Unit
        override fun verify(key: java.security.PublicKey?, sigProvider: String?) = Unit
        override fun toString(): String = "FakeX509Certificate"
        override fun getPublicKey(): java.security.PublicKey = throw UnsupportedOperationException()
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
