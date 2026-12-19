package by.schoolbypro.data.network

import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.ui.components.sanitizeHttpUrl
import by.schoolbypro.ui.components.sanitizeSchoolsByHttpsUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.Cookie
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
        assertNull(sanitizeHttpUrl("https://user:pass@schools.by/news/1"))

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
        assertEquals(
            "https://schools.by/news",
            sanitizeHttpUrl("schools.by/news", requireHttps = true)
        )
        assertEquals(
            "https://schools.by/news",
            sanitizeHttpUrl("schools.by/news", requireHttps = false)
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
    fun `cookieJar saves clearance cookies and updates tokens without clobbering subdomain`() {
        val fakeStorage = FakeSessionStorage(
            sessionCookie = "initial-session",
            csrfToken = "initial-csrf"
        )
        val jar = PersistentCookieJar(fakeStorage)
        val loginUrl = "https://schools.by/login".toHttpUrl()

        val clearanceCookie = Cookie.Builder()
            .name("cf_clearance")
            .value("clear-xyz")
            .domain("schools.by")
            .path("/")
            .secure()
            .build()
        val csrfCookie = Cookie.Builder()
            .name("csrftoken")
            .value("fresh-csrf-999")
            .domain("schools.by")
            .path("/")
            .secure()
            .build()

        jar.saveFromResponse(loginUrl, listOf(clearanceCookie, csrfCookie))

        assertEquals(0, fakeStorage.saveSessionCalls)
        assertEquals("minsk", fakeStorage.getSubdomain())
        assertEquals("fresh-csrf-999", fakeStorage.getCsrfToken())

        val sent = jar.loadForRequest("https://gymn27minsk.schools.by/m/pupil/1".toHttpUrl())
        assertTrue(sent.any { it.name == "cf_clearance" && it.value == "clear-xyz" })
        assertTrue(sent.any { it.name == "csrftoken" && it.value == "fresh-csrf-999" })
    }

    @Test
    fun `resolveCaptchaUrl validates finalUrl and builds safe subdomain fallback`() {
        assertEquals(
            "https://minsk.schools.by/captcha/?next=/",
            SchoolsByRemoteDataSourceImpl.resolveCaptchaUrl(
                subdomain = "gymn1",
                finalUrl = "https://minsk.schools.by/captcha/?next=/"
            )
        )
        assertEquals(
            "https://gymn1.schools.by/captcha/",
            SchoolsByRemoteDataSourceImpl.resolveCaptchaUrl(
                subdomain = "gymn1",
                finalUrl = "https://evil.com/captcha/"
            )
        )
        assertEquals(
            "https://schools.by/captcha/",
            SchoolsByRemoteDataSourceImpl.resolveCaptchaUrl(subdomain = "../bad", finalUrl = null)
        )
        assertEquals(
            "https://schools.by/captcha/",
            SchoolsByRemoteDataSourceImpl.resolveCaptchaUrl(subdomain = null, finalUrl = null)
        )
    }

    @Test
    fun `isCaptchaChallenge and isLoginRedirect detect challenge and expired sessions`() {
        assertTrue(SchoolsByRemoteDataSourceImpl.isCaptchaChallenge("https://schools.by/captcha/", "<html></html>"))
        assertTrue(SchoolsByRemoteDataSourceImpl.isCaptchaChallenge("https://schools.by/login", "<div id=\"captcha_wrapper\"></div>"))
        assertFalse(SchoolsByRemoteDataSourceImpl.isCaptchaChallenge("https://minsk.schools.by/pupil/1", "<html>Diary</html>"))

        assertTrue(SchoolsByRemoteDataSourceImpl.isLoginRedirect("https://schools.by/login", "<form></form>"))
        assertTrue(SchoolsByRemoteDataSourceImpl.isLoginRedirect("https://minsk.schools.by/pupil/1", "<form action=\"/login\"><input name=\"csrfmiddlewaretoken\"></form>"))
        assertFalse(SchoolsByRemoteDataSourceImpl.isLoginRedirect("https://minsk.schools.by/pupil/1", "<html><h1>Профиль ученика</h1></html>"))
    }

    @Test
    fun `parseAiaExtensionBytes extracts only id-ad-caIssuers URIs and ignores malformed input`() {
        val ocspOid = byteArrayOf(0x06, 0x08, 0x2B, 0x06, 0x01, 0x05, 0x05, 0x07, 0x30, 0x01)
        val ocspUri = "http://ocsp.example.com".toByteArray(Charsets.US_ASCII)
        val ocspDesc = derTlv(0x30, ocspOid + derTlv(0x86, ocspUri))

        val caIssuersOid = byteArrayOf(0x06, 0x08, 0x2B, 0x06, 0x01, 0x05, 0x05, 0x07, 0x30, 0x02)
        val caUri1 = "http://crt.sectigo.com/SectigoRSA.crt".toByteArray(Charsets.US_ASCII)
        val caUri2 = "https://crt.sectigo.com/SectigoECC.crt".toByteArray(Charsets.US_ASCII)
        val caDesc1 = derTlv(0x30, caIssuersOid + derTlv(0x86, caUri1))
        val caDesc2 = derTlv(0x30, caIssuersOid + derTlv(0x86, caUri2))

        val aiaExtDer = derTlv(0x04, derTlv(0x30, ocspDesc + caDesc1 + caDesc2))
        assertEquals(
            listOf(
                "http://crt.sectigo.com/SectigoRSA.crt",
                "https://crt.sectigo.com/SectigoECC.crt"
            ),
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
    fun `readHttpResponseIncrementally completes on Content-Length without waiting for EOF`() {
        val payload = "HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\nCERT".toByteArray(Charsets.ISO_8859_1)
        var offset = 0
        val hangingStream = object : java.io.InputStream() {
            override fun read(): Int {
                return if (offset < payload.size) payload[offset++].toInt() and 0xFF
                else throw AssertionError("Should not block/read past Content-Length")
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (offset >= payload.size) {
                    throw AssertionError("Should not block/read past Content-Length")
                }
                val toCopy = minOf(len, payload.size - offset)
                System.arraycopy(payload, offset, b, off, toCopy)
                offset += toCopy
                return toCopy
            }
        }
        val outcome = SchoolsByTlsSupport.readHttpResponseIncrementally(hangingStream)
        assertTrue(outcome is SchoolsByTlsSupport.FetchOutcome.Body)
        assertEquals(
            "CERT",
            String((outcome as SchoolsByTlsSupport.FetchOutcome.Body).bytes, Charsets.ISO_8859_1)
        )

        val redirectRaw = "HTTP/1.1 302 Found\r\nLocation: http://crt.sectigo.com/next.crt\r\nContent-Length: 0\r\n\r\n"
            .toByteArray(Charsets.ISO_8859_1)
        val redirectOutcome = SchoolsByTlsSupport.readHttpResponseIncrementally(
            java.io.ByteArrayInputStream(redirectRaw)
        )
        assertEquals(
            SchoolsByTlsSupport.FetchOutcome.Redirect("http://crt.sectigo.com/next.crt"),
            redirectOutcome
        )
    }

    @Test
    fun `orderCertificateChain orders leaf to issuing intermediates`() {
        val leaf = FakeX509Certificate(
            byteArrayOf(1),
            aiaExtension = null,
            subjectDn = "CN=schools.by",
            issuerDn = "CN=Intermediate1"
        )
        val int1 = FakeX509Certificate(
            byteArrayOf(2),
            aiaExtension = null,
            subjectDn = "CN=Intermediate1",
            issuerDn = "CN=Intermediate2"
        )
        val int2 = FakeX509Certificate(
            byteArrayOf(3),
            aiaExtension = null,
            subjectDn = "CN=Intermediate2",
            issuerDn = "CN=RootCA"
        )

        val ordered = SchoolsByTlsSupport.orderCertificateChain(
            initialChain = arrayOf(leaf, int1),
            fetchedIntermediates = listOf(int2, int1, FakeX509Certificate(byteArrayOf(2), null, subjectDn = "CN=Intermediate1", issuerDn = "CN=Intermediate2"))
        )
        assertEquals(3, ordered.size)
        assertEquals("CN=schools.by", ordered[0].subjectX500Principal.name)
        assertEquals("CN=Intermediate1", ordered[1].subjectX500Principal.name)
        assertEquals("CN=Intermediate2", ordered[2].subjectX500Principal.name)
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
        val leafCert = FakeX509Certificate(
            byteArrayOf(1),
            aiaExtension = caIssuersDer,
            subjectDn = "CN=minsk.schools.by",
            issuerDn = "CN=IntermediateCA"
        )
        val intermediateCert = FakeX509Certificate(
            byteArrayOf(2),
            aiaExtension = null,
            subjectDn = "CN=IntermediateCA",
            issuerDn = "CN=RootCA"
        )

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
    fun `loadVerifiedGlobalSignRootR46 verifies official SHA-256 root and augments TrustManager`() {
        val root = SchoolsByTlsSupport.loadVerifiedGlobalSignRootR46()
        assertTrue(root.subjectX500Principal.name.contains("GlobalSign Root R46"))

        val platform = SchoolsByTlsSupport.createPlatformTrustManager()
        val augmented = SchoolsByTlsSupport.createSchoolsByAugmentedTrustManager(platform)
        assertTrue(augmented != null)
        assertTrue(augmented!!.acceptedIssuers.any { it.encoded.contentEquals(root.encoded) })
    }

    @Test
    fun `SchoolsByTrustManager uses domainFallbackDelegate strictly for schools by`() {
        val leafCert = FakeX509Certificate(
            byteArrayOf(1),
            aiaExtension = null,
            subjectDn = "CN=schools.by",
            issuerDn = "CN=GlobalSign GCC R46 EV TLS CA 2020"
        )
        val missingAnchorDelegate = object : javax.net.ssl.X509ExtendedTrustManager() {
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) = Unit
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, socket: java.net.Socket?) = Unit
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, engine: javax.net.ssl.SSLEngine?) = Unit
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) {
                throw java.security.cert.CertificateException(
                    "Missing anchor",
                    java.security.cert.CertPathValidatorException("Trust anchor for certification path not found.")
                )
            }
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, socket: java.net.Socket?) =
                checkServerTrusted(chain, authType)
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, engine: javax.net.ssl.SSLEngine?) =
                checkServerTrusted(chain, authType)
        }
        val r46DomainDelegate = object : javax.net.ssl.X509ExtendedTrustManager() {
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) = Unit
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, socket: java.net.Socket?) = Unit
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, engine: javax.net.ssl.SSLEngine?) = Unit
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, socket: java.net.Socket?) = Unit
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?, engine: javax.net.ssl.SSLEngine?) = Unit
        }

        var fetcherCalled = false
        val manager = SchoolsByTlsSupport.SchoolsByTrustManager(
            delegate = missingAnchorDelegate,
            intermediateFetcher = {
                fetcherCalled = true
                emptyList()
            },
            domainFallbackDelegate = r46DomainDelegate
        )

        val verified = manager.checkServerTrusted(arrayOf(leafCert), "RSA", "schools.by")
        assertEquals(1, verified.size)
        assertFalse(fetcherCalled)

        val evilLeaf = FakeX509Certificate(byteArrayOf(7), null, subjectDn = "CN=evil.com", issuerDn = "CN=EvilCA")
        assertThrows(java.security.cert.CertificateException::class.java) {
            manager.checkServerTrusted(arrayOf(evilLeaf), "RSA", "evil.com")
        }
    }

    @Test
    fun `formatTlsError maps certificate exceptions to typed TLS errors`() {
        val certPathErr = java.security.cert.CertPathValidatorException("Trust anchor for certification path not found.")
        val mapped = SchoolsByTlsSupport.formatTlsError(javax.net.ssl.SSLHandshakeException("Handshake failed").apply { initCause(certPathErr) })
        assertTrue(mapped is TlsCertificateException)
        assertTrue(mapped!!.message!!.contains("SSL"))

        val expired = SchoolsByTlsSupport.formatTlsError(java.security.cert.CertificateExpiredException("expired"))
        assertTrue(expired is TlsCertificateException)
        assertTrue(expired!!.message!!.contains("device date"))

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
        private val aiaExtension: ByteArray?,
        private val subjectDn: String = "CN=schools.by",
        private val issuerDn: String = "CN=CA"
    ) : java.security.cert.X509Certificate() {
        private val subjectPrincipal = javax.security.auth.x500.X500Principal(subjectDn)
        private val issuerPrincipal = javax.security.auth.x500.X500Principal(issuerDn)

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
        override fun getIssuerDN(): java.security.Principal = issuerPrincipal
        override fun getSubjectDN(): java.security.Principal = subjectPrincipal
        override fun getIssuerX500Principal(): javax.security.auth.x500.X500Principal = issuerPrincipal
        override fun getSubjectX500Principal(): javax.security.auth.x500.X500Principal = subjectPrincipal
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

    @Test
    fun `host-only subdomain cookie is not sent to sibling subdomains`() {
        val fakeStorage = FakeSessionStorage(sessionCookie = null, csrfToken = null)
        val jar = PersistentCookieJar(fakeStorage)
        val hostCookie = Cookie.Builder()
            .name("cf_clearance")
            .value("host-only-value")
            .hostOnlyDomain("gymn27minsk.schools.by")
            .path("/")
            .secure()
            .build()
        jar.saveFromResponse("https://gymn27minsk.schools.by/".toHttpUrl(), listOf(hostCookie))

        val sentToOwner = jar.loadForRequest("https://gymn27minsk.schools.by/pupil/1".toHttpUrl())
        assertTrue(sentToOwner.any { it.name == "cf_clearance" && it.value == "host-only-value" })

        val sentToSibling = jar.loadForRequest("https://minsk.schools.by/pupil/1".toHttpUrl())
        assertFalse(sentToSibling.any { it.name == "cf_clearance" })
    }

    @Test
    fun `same-name cookies on different paths are both kept and scoped by path`() {
        val fakeStorage = FakeSessionStorage(sessionCookie = null, csrfToken = null)
        val jar = PersistentCookieJar(fakeStorage)
        val rootCookie = Cookie.Builder()
            .name("shared")
            .value("root-value")
            .domain("schools.by")
            .path("/")
            .secure()
            .build()
        val pupilCookie = Cookie.Builder()
            .name("shared")
            .value("pupil-value")
            .domain("schools.by")
            .path("/pupil/")
            .secure()
            .build()
        jar.saveFromResponse(
            "https://schools.by/".toHttpUrl(),
            listOf(rootCookie, pupilCookie)
        )

        val pupilRequest = jar.loadForRequest("https://schools.by/pupil/123".toHttpUrl())
        assertEquals(
            setOf("root-value", "pupil-value"),
            pupilRequest.filter { it.name == "shared" }.map { it.value }.toSet()
        )

        val otherRequest = jar.loadForRequest("https://schools.by/news".toHttpUrl())
        assertEquals(
            listOf("root-value"),
            otherRequest.filter { it.name == "shared" }.map { it.value }
        )
    }

    private class FakeSessionStorage(
        private var sessionCookie: String?,
        private var csrfToken: String?
    ) : SessionStorage {
        var saveSessionCalls: Int = 0
        private val _completedHomeworkKeysFlow = MutableStateFlow<Set<String>>(emptySet())
        private val _unseenNewMarkKeysFlow = MutableStateFlow<Set<String>>(emptySet())

        override val completedHomeworkKeysFlow: StateFlow<Set<String>> = _completedHomeworkKeysFlow
        override val unseenNewMarkKeysFlow: StateFlow<Set<String>> = _unseenNewMarkKeysFlow

        override fun saveSession(
            subdomain: String,
            pupilId: String,
            pupilName: String?,
            schoolName: String?,
            sessionCookie: String?,
            csrfToken: String?
        ) {
            saveSessionCalls++
            if (sessionCookie != null) this.sessionCookie = sessionCookie
            if (csrfToken != null) this.csrfToken = csrfToken
        }

        override fun saveCookies(sessionCookie: String?, csrfToken: String?) {
            if (!sessionCookie.isNullOrBlank()) this.sessionCookie = sessionCookie
            if (!csrfToken.isNullOrBlank()) this.csrfToken = csrfToken
        }

        override fun saveProfileDetails(pupilName: String?, schoolName: String?, className: String?) = Unit
        override fun getSubdomain(): String? = "minsk"
        override fun getPupilId(): String? = "1"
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
        override fun getCompletedHomeworkKeys(): Set<String> = _completedHomeworkKeysFlow.value
        override fun setHomeworkCompleted(lessonKey: String, completed: Boolean) = Unit
        override fun getUnseenNewMarkKeys(): Set<String> = _unseenNewMarkKeysFlow.value
        override fun addUnseenNewMarkKeys(keys: Collection<String>) = Unit
        override fun clearUnseenNewMarkKeys() = Unit
        override fun removeUnseenNewMarkKey(key: String) = Unit
        override fun hasAskedNotificationPermission(): Boolean = false
        override fun setNotificationPermissionAsked() = Unit
    }
}
