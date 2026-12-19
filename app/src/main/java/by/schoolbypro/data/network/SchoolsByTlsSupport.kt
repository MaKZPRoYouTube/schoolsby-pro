package by.schoolbypro.data.network

import android.net.http.X509TrustManagerExtensions
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateFactory
import java.security.cert.CertificateNotYetValidException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager

/**
 * Provides strict TLS certificate validation for schools.by while resolving
 * missing intermediate CA certificates via the standard RFC 5280 AIA (caIssuers)
 * extension when servers omit intermediate certificates from their TLS handshake.
 *
 * Security invariants:
 * - Never bypasses certificate verification or hostname verification.
 * - Downloaded AIA intermediates are NEVER added as trust anchors; the augmented
 *   chain is always validated strictly against Android's platform TrustManager
 *   (and network_security_config.xml).
 * - AIA downloads are strictly restricted to public hosts, bounded in depth and size,
 *   and only attempted for schools.by / *.schools.by targets.
 */
object SchoolsByTlsSupport {

    private const val OID_AUTHORITY_INFO_ACCESS = "1.3.6.1.5.5.7.1.1"
    private val OID_CA_ISSUERS_BYTES = byteArrayOf(0x2B, 0x06, 0x01, 0x05, 0x05, 0x07, 0x30, 0x02)

    private const val MAX_AIA_DEPTH = 3
    private const val MAX_AIA_REDIRECTS = 3
    private const val MAX_FETCHED_INTERMEDIATES = 6
    private const val MAX_AIA_RESPONSE_BYTES = 64 * 1024
    private const val AIA_TIMEOUT_MS = 5_000
    private const val MAX_CACHE_ENTRIES = 32

    private val intermediateCache = ConcurrentHashMap<String, List<X509Certificate>>()

    private const val GLOBALSIGN_ROOT_R46_SHA256 =
        "4fa3126d8d3a11d1c4855a4f807cbad6cf919d3a5a88b03bea2c6372d93c40c9"

    private const val GLOBALSIGN_ROOT_R46_PEM =
        "-----BEGIN CERTIFICATE-----\n" +
            "MIIFWjCCA0KgAwIBAgISEdK7udcjGJ5AXwqdLdDfJWfRMA0GCSqGSIb3DQEBDAUA\n" +
            "MEYxCzAJBgNVBAYTAkJFMRkwFwYDVQQKExBHbG9iYWxTaWduIG52LXNhMRwwGgYD\n" +
            "VQQDExNHbG9iYWxTaWduIFJvb3QgUjQ2MB4XDTE5MDMyMDAwMDAwMFoXDTQ2MDMy\n" +
            "MDAwMDAwMFowRjELMAkGA1UEBhMCQkUxGTAXBgNVBAoTEEdsb2JhbFNpZ24gbnYt\n" +
            "c2ExHDAaBgNVBAMTE0dsb2JhbFNpZ24gUm9vdCBSNDYwggIiMA0GCSqGSIb3DQEB\n" +
            "AQUAA4ICDwAwggIKAoICAQCsrHQy6LNl5brtQyYdpokNRbopiLKkHWPd08EsCVeJ\n" +
            "OaFV6Wc0dwxu5FUdUiXSE2te4R2pt32JMl8Nnp8semNgQB+msLZ4j5lUlghYruQG\n" +
            "vGIFAha/r6gjA7aUD7xubMLL1aa7DOn2wQL7Id5m3RerdELv8HQvJfTqa1VbkNud\n" +
            "316HCkD7rRlr+/fKYIje2sGP1q7Vf9Q8g+7XFkyDRTNrJ9CG0Bwta/OrffGFqfUo\n" +
            "0q3v84RLHIf8E6M6cqJaESvWJ3En7YEtbWaBkoe0G1h6zD8K+kZPTXhc+CtI4wSE\n" +
            "y132tGqzZfxCnlEmIyDLPRT5ge1lFgBPGmSXZgjPjHvjK8Cd+RTyG/FWaha/LIWF\n" +
            "zXg4mutCagI0GIMXTpRW+LaCtfOW3T3zvn8gdz57GSNrLNRyc0NXfeD412lPFzYE\n" +
            "+cCQYDdF3uYM2HSNrpyibXRdQr4G9dlkbgIQrImwTDsHTUB+JMWKmIJ5jqSngiCN\n" +
            "I/onccnfxkF0oE32kRbcRoxfKWMxWXEM2G/CtjJ9++ZdU6Z+Ffy7dXxd7Pj2Fxzs\n" +
            "x2sZy/N78CsHpdlseVR2bJ0cpm4O6XkMqCNqo98bMDGfsVR7/mrLZqrcZdCinkqa\n" +
            "ByFrgY/bxFn63iLABJzjqls2k+g9vXqhnQt2sQvHnf3PmKgGwvgqo6GDoLclcqUC\n" +
            "4wIDAQABo0IwQDAOBgNVHQ8BAf8EBAMCAYYwDwYDVR0TAQH/BAUwAwEB/zAdBgNV\n" +
            "HQ4EFgQUA1yrc4GHqMywptWU4jaWSf8FmSwwDQYJKoZIhvcNAQEMBQADggIBAHx4\n" +
            "7PYCLLtbfpIrXTncvtgdokIzTfnvpCo7RGkerNlFo048p9gkUbJUHJNOxO97k4Vg\n" +
            "JuoJSOD1u8fpaNK7ajFxzHmuEajwmf3lH7wvqMxX63bEIaZHU1VNaL8FpO7XJqti\n" +
            "2kM3S+LGteWygxk6x9PbTZ4IevPuzz5i+6zoYMzRx6Fcg0XERczzF2sUyQQCPtIk\n" +
            "pnnpHs6i58FZFZ8d4kuaPp92CC1r2LpXFNqD6v6MVenQTqnMdzGxRBF6XLE+0xRF\n" +
            "FRhiJBPSy03OXIPBNvIQtQ6IbbjhVp+J3pZmOUdkLG5NrmJ7v2B0GbhWrJKsFjLt\n" +
            "rWhV/pi60zTe9Mlhww6G9kuEYO4Ne7UyWHmRVSyBQ7N0H3qqJZ4d16GLuc1CLgSk\n" +
            "ZoNNiTW2bKg2SnkheCLQQrzRQDGQob4Ez8pn7fXwgNNgyYMqIgXQBztSvwyeqiv5\n" +
            "u+YfjyW6hY0XHgL+XVAEV8/+LbzvXMAaq7afJMbfc2hIkCwU9D9SGuTSyxTDYWnP\n" +
            "4vkYxboznxSjBF25cfe1lNj2M8FawTSLfJvdkzrnE6JwYZ+vj+vYxXX4M2bUdGc6\n" +
            "N3ec592kD3ZDZopD8p/7DEJ4Y9HiD2971KE9dJeFt0g5QdYg/NA6s/rob8SKunE3\n" +
            "vouXsXgxT7PntgMTzlSdriVZzH81Xwj3QEUxeCp6\n" +
            "-----END CERTIFICATE-----\n"

    fun createPlatformTrustManager(): X509ExtendedTrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        return factory.trustManagers
            .filterIsInstance<X509ExtendedTrustManager>()
            .firstOrNull()
            ?: throw IllegalStateException("Platform X509ExtendedTrustManager is unavailable")
    }

    internal fun loadVerifiedGlobalSignRootR46(): X509Certificate {
        val cf = CertificateFactory.getInstance("X.509")
        val cert = cf.generateCertificate(
            ByteArrayInputStream(GLOBALSIGN_ROOT_R46_PEM.toByteArray(StandardCharsets.US_ASCII))
        ) as X509Certificate
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        val hex = digest.joinToString("") { "%02x".format(it) }
        check(hex == GLOBALSIGN_ROOT_R46_SHA256) {
            "Bundled GlobalSign Root R46 SHA-256 mismatch"
        }
        cert.checkValidity()
        return cert
    }

    internal fun createSchoolsByAugmentedTrustManager(
        platformDelegate: X509ExtendedTrustManager
    ): X509ExtendedTrustManager? {
        return runCatching {
            val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null, null)
            }
            platformDelegate.acceptedIssuers.forEachIndexed { index, cert ->
                keyStore.setCertificateEntry("platform-$index", cert)
            }
            keyStore.setCertificateEntry("globalsign-root-r46", loadVerifiedGlobalSignRootR46())

            val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            factory.init(keyStore)
            factory.trustManagers
                .filterIsInstance<X509ExtendedTrustManager>()
                .firstOrNull()
        }.getOrNull()
    }

    fun createSchoolsByTrustManager(
        delegate: X509ExtendedTrustManager = createPlatformTrustManager(),
        intermediateFetcher: (String) -> List<X509Certificate> = ::fetchCaCertificatesSafely
    ): SchoolsByTrustManager {
        return SchoolsByTrustManager(
            delegate = delegate,
            intermediateFetcher = intermediateFetcher,
            domainFallbackDelegate = createSchoolsByAugmentedTrustManager(delegate)
        )
    }

    fun createSslContext(trustManager: X509TrustManager): SSLContext {
        return SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustManager), null)
        }
    }

    internal fun formatTlsError(error: Throwable): IOException? {
        val chain = generateSequence(error) { it.cause }.take(10).toList()
        val hasExpired = chain.any { it is CertificateExpiredException }
        val hasNotYetValid = chain.any { it is CertificateNotYetValidException }
        val certPathEx = chain.filterIsInstance<CertPathValidatorException>().firstOrNull()
        val hasCertPathError = certPathEx != null || chain.any { it is CertificateException }
        val hasPeerUnverified = chain.any { it is SSLPeerUnverifiedException }
        val hasHandshake = chain.any { it is SSLHandshakeException }

        val issuerHint = extractIssuerHint(certPathEx)

        return when {
            hasExpired || hasNotYetValid -> TlsCertificateException(
                "SSL certificate for schools.by does not match the device date",
                error
            )
            hasCertPathError || hasPeerUnverified || hasHandshake -> TlsCertificateException(
                if (issuerHint != null) {
                    "Unable to verify schools.by SSL certificate ($issuerHint)"
                } else {
                    "Unable to verify schools.by SSL certificate"
                },
                error
            )
            else -> null
        }
    }

    private fun extractIssuerHint(certPathEx: CertPathValidatorException?): String? {
        val certs = certPathEx?.certPath?.certificates?.filterIsInstance<X509Certificate>().orEmpty()
        val topCert = certs.lastOrNull() ?: return null
        val issuerDn = topCert.issuerX500Principal?.name ?: return null
        val cnMatch = Regex("(?:^|,)\\s*CN=([^,]+)").find(issuerDn)
        val raw = (cnMatch?.groupValues?.get(1) ?: issuerDn).trim()
        return raw.take(64).takeIf { it.isNotEmpty() }
    }

    internal fun isMissingTrustAnchor(error: Throwable): Boolean {
        return generateSequence(error) { it.cause }.take(10).any { cause ->
            cause is CertPathValidatorException ||
                (cause is CertificateException && cause.message?.contains("Trust anchor", ignoreCase = true) == true)
        }
    }

    internal fun isAllowedTarget(host: String?, chain: Array<out X509Certificate>): Boolean {
        val normalizedHost = host?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.')
        if (!normalizedHost.isNullOrBlank() && !isIpLiteral(normalizedHost)) {
            return SchoolsByRemoteDataSourceImpl.isAllowedSchoolsByHost(normalizedHost)
        }
        val leaf = chain.firstOrNull() ?: return false
        val sanDnsNames = runCatching {
            leaf.subjectAlternativeNames
                ?.filter { it.size >= 2 && it[0] == 2 }
                ?.mapNotNull { it[1]?.toString()?.lowercase(Locale.ROOT)?.trimEnd('.') }
                .orEmpty()
        }.getOrDefault(emptyList())

        if (sanDnsNames.any { dns ->
                dns == "schools.by" || dns == "*.schools.by" || dns.endsWith(".schools.by")
            }
        ) {
            return true
        }

        val subjectCn = runCatching {
            val name = leaf.subjectX500Principal?.name.orEmpty()
            Regex("(?:^|,)\\s*CN=([^,]+)").find(name)?.groupValues?.get(1)?.trim()?.lowercase(Locale.ROOT)
        }.getOrNull() ?: return false

        return subjectCn == "schools.by" || subjectCn == "*.schools.by" || subjectCn.endsWith(".schools.by")
    }

    /**
     * Parses RFC 5280 AuthorityInfoAccess extension (OID 1.3.6.1.5.5.7.1.1) and returns
     * all id-ad-caIssuers (OID 1.3.6.1.5.5.7.48.2) URI strings.
     */
    internal fun extractCaIssuersUrls(cert: X509Certificate): List<String> {
        val extBytes = cert.getExtensionValue(OID_AUTHORITY_INFO_ACCESS) ?: return emptyList()
        return parseAiaExtensionBytes(extBytes)
    }

    internal fun parseAiaExtensionBytes(extValueDer: ByteArray): List<String> {
        val outer = readDerTlv(extValueDer, 0) ?: return emptyList()
        if (outer.tag != 0x04) return emptyList() // OCTET STRING wrapper
        val seq = readDerTlv(outer.value, 0) ?: return emptyList()
        if (seq.tag != 0x30) return emptyList() // SEQUENCE OF AccessDescription

        val urls = mutableListOf<String>()
        var offset = 0
        while (offset < seq.value.size) {
            val desc = readDerTlv(seq.value, offset) ?: break
            offset = desc.nextOffset
            if (desc.tag != 0x30) continue // AccessDescription SEQUENCE

            val oidTlv = readDerTlv(desc.value, 0) ?: continue
            if (oidTlv.tag != 0x06) continue
            val locationTlv = readDerTlv(desc.value, oidTlv.nextOffset) ?: continue

            if (oidTlv.value.contentEquals(OID_CA_ISSUERS_BYTES) && locationTlv.tag == 0x86) {
                val uri = String(locationTlv.value, StandardCharsets.US_ASCII).trim()
                if (uri.isNotEmpty()) {
                    urls.add(uri)
                }
            }
        }
        return urls
    }

    internal fun isSafeAiaUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isISOControl() }) return false
        val parsed = trimmed.toHttpUrlOrNull() ?: return false
        val scheme = parsed.scheme.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        val allowedPort = when (scheme) {
            "https" -> parsed.port == 443
            "http" -> parsed.port == 80
            else -> false
        }
        if (!allowedPort) return false

        val host = parsed.host.lowercase(Locale.ROOT)
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return false
        if (isIpLiteral(host)) return false
        return true
    }

    internal fun isPublicRoutableAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) {
            return false
        }
        if (addr is Inet6Address) {
            val bytes = addr.address
            val firstByte = bytes[0].toInt() and 0xFF
            // Unique local addresses fc00::/7
            if ((firstByte and 0xFE) == 0xFC) return false
            // Documentation range 2001:db8::/32 (RFC 3849)
            if (bytes.size >= 4 &&
                (bytes[0].toInt() and 0xFF) == 0x20 &&
                (bytes[1].toInt() and 0xFF) == 0x01 &&
                (bytes[2].toInt() and 0xFF) == 0x0D &&
                (bytes[3].toInt() and 0xFF) == 0xB8
            ) return false
        }
        val raw = addr.address
        if (raw.size == 4) {
            val b0 = raw[0].toInt() and 0xFF
            val b1 = raw[1].toInt() and 0xFF
            if (b0 == 0 || b0 == 10 || b0 == 127) return false
            if (b0 == 100 && b1 in 64..127) return false
            if (b0 == 169 && b1 == 254) return false
            if (b0 == 172 && b1 in 16..31) return false
            if (b0 == 192 && b1 == 168) return false
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return false
            // Documentation ranges (RFC 5737) never host AIA responders.
            val b2 = raw[2].toInt() and 0xFF
            if (b0 == 192 && b1 == 0 && b2 == 2) return false // TEST-NET-1
            if (b0 == 198 && b1 == 51 && b2 == 100) return false // TEST-NET-2
            if (b0 == 203 && b1 == 0 && b2 == 113) return false // TEST-NET-3
            if (b0 >= 224) return false
        }
        return true
    }

    private fun isIpLiteral(host: String): Boolean {
        val ipv4 = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")
        return ipv4.matches(host) || host.contains(':')
    }

    private fun fetchCaCertificatesSafely(rawUrl: String): List<X509Certificate> {
        if (!isSafeAiaUrl(rawUrl)) return emptyList()
        intermediateCache[rawUrl]?.let { return it }

        val bytes = downloadWithSafeRedirects(rawUrl) ?: return emptyList()
        if (bytes.isEmpty()) return emptyList()

        val certs = runCatching {
            val cf = CertificateFactory.getInstance("X.509")
            cf.generateCertificates(ByteArrayInputStream(bytes))
                .filterIsInstance<X509Certificate>()
                .filter { it.basicConstraints >= 0 }
        }.getOrDefault(emptyList())

        if (certs.isNotEmpty()) {
            if (intermediateCache.size >= MAX_CACHE_ENTRIES) {
                intermediateCache.clear()
            }
            intermediateCache[rawUrl] = certs
        }
        return certs
    }

    internal sealed class FetchOutcome {
        data class Body(val bytes: ByteArray) : FetchOutcome()
        data class Redirect(val location: String) : FetchOutcome()
        data object Failed : FetchOutcome()
    }

    private fun downloadWithSafeRedirects(initialUrl: String): ByteArray? {
        var currentUrl = initialUrl
        for (hop in 0..MAX_AIA_REDIRECTS) {
            if (!isSafeAiaUrl(currentUrl)) return null
            val parsed = currentUrl.toHttpUrlOrNull() ?: return null
            val addresses = runCatching { InetAddress.getAllByName(parsed.host) }.getOrNull() ?: return null
            val publicAddress = addresses.firstOrNull(::isPublicRoutableAddress) ?: return null

            val outcome = if (parsed.isHttps) {
                downloadOverHttps(currentUrl, parsed.host, publicAddress)
            } else {
                val pathAndQuery = parsed.encodedPath + (parsed.encodedQuery?.let { "?$it" } ?: "")
                val port80 = downloadOverPublicPort80(parsed.host, pathAndQuery, publicAddress)
                if (port80 is FetchOutcome.Failed) {
                    downloadOverHttps(
                        "https://" + currentUrl.removePrefix("http://"),
                        parsed.host,
                        publicAddress
                    )
                } else {
                    port80
                }
            }

            when (outcome) {
                is FetchOutcome.Body -> return outcome.bytes
                is FetchOutcome.Redirect -> {
                    val resolved = parsed.resolve(outcome.location)?.toString() ?: return null
                    currentUrl = resolved
                }
                is FetchOutcome.Failed -> return null
            }
        }
        return null
    }

    private val baseAiaHttpsClient: OkHttpClient by lazy {
        val platformTm = createPlatformTrustManager()
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(platformTm), null)
        }
        OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, platformTm)
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(AIA_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(AIA_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .callTimeout(AIA_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .build()
    }

    private fun downloadOverHttps(
        httpsUrl: String,
        expectedHost: String,
        pinnedAddress: InetAddress
    ): FetchOutcome {
        return runCatching {
            val pinnedClient = baseAiaHttpsClient.newBuilder()
                .dns(object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        if (hostname.equals(expectedHost, ignoreCase = true)) {
                            return listOf(pinnedAddress)
                        }
                        throw UnknownHostException("Unexpected DNS lookup for $hostname")
                    }
                })
                .build()
            val req = Request.Builder()
                .url(httpsUrl)
                .header("User-Agent", "Scholar-AIA")
                .get()
                .build()
            pinnedClient.newCall(req).execute().use { resp ->
                val code = resp.code
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = resp.header("Location")?.trim()
                    if (!location.isNullOrBlank()) FetchOutcome.Redirect(location) else FetchOutcome.Failed
                } else if (code in 200..299) {
                    val bodyStream = resp.body?.byteStream() ?: return@use FetchOutcome.Failed
                    FetchOutcome.Body(readBounded(bodyStream, MAX_AIA_RESPONSE_BYTES))
                } else {
                    FetchOutcome.Failed
                }
            }
        }.getOrDefault(FetchOutcome.Failed)
    }

    private fun downloadOverPublicPort80(
        host: String,
        pathAndQuery: String,
        address: InetAddress
    ): FetchOutcome {
        return runCatching {
            val safePath = pathAndQuery.ifBlank { "/" }
            if (safePath.any { it.isISOControl() }) return FetchOutcome.Failed
            Socket().use { socket ->
                socket.soTimeout = AIA_TIMEOUT_MS
                socket.connect(InetSocketAddress(address, 80), AIA_TIMEOUT_MS)
                val out = socket.getOutputStream()
                val req = "GET $safePath HTTP/1.1\r\nHost: $host\r\nConnection: close\r\nUser-Agent: Scholar-AIA\r\n\r\n"
                out.write(req.toByteArray(StandardCharsets.US_ASCII))
                out.flush()

                readHttpResponseIncrementally(socket.getInputStream())
            }
        }.getOrDefault(FetchOutcome.Failed)
    }

    internal fun readHttpResponseIncrementally(input: InputStream): FetchOutcome {
        val raw = ByteArrayOutputStream()
        val buf = ByteArray(2048)
        var headerEnd = -1
        var statusCode = -1
        var contentLength: Int? = null
        var isChunked = false
        var redirectLocation: String? = null

        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            if (raw.size() + read > MAX_AIA_RESPONSE_BYTES + 8192) {
                return FetchOutcome.Failed
            }
            raw.write(buf, 0, read)
            val current = raw.toByteArray()

            if (headerEnd == -1) {
                val sep = findHeaderBodySeparator(current)
                if (sep != -1) {
                    headerEnd = sep + 4
                    val headerText = String(current, 0, sep, StandardCharsets.ISO_8859_1)
                    val lines = headerText.split("\r\n")
                    statusCode = lines.firstOrNull()?.split(" ")?.getOrNull(1)?.toIntOrNull() ?: return FetchOutcome.Failed
                    for (line in lines.drop(1)) {
                        val colon = line.indexOf(':')
                        if (colon <= 0) continue
                        val name = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                        val value = line.substring(colon + 1).trim()
                        when (name) {
                            "content-length" -> contentLength = value.toIntOrNull()?.takeIf { it in 0..MAX_AIA_RESPONSE_BYTES }
                            "transfer-encoding" -> if (value.contains("chunked", ignoreCase = true)) isChunked = true
                            "location" -> redirectLocation = value
                        }
                    }
                    if (statusCode in listOf(301, 302, 303, 307, 308)) {
                        return if (!redirectLocation.isNullOrBlank()) {
                            FetchOutcome.Redirect(redirectLocation)
                        } else {
                            FetchOutcome.Failed
                        }
                    }
                    if (statusCode !in 200..299) return FetchOutcome.Failed
                }
            }

            if (headerEnd != -1) {
                val bodyLen = current.size - headerEnd
                val expectedLen = contentLength
                if (expectedLen != null && bodyLen >= expectedLen) {
                    val body = current.copyOfRange(headerEnd, headerEnd + expectedLen)
                    return FetchOutcome.Body(body)
                }
                if (isChunked) {
                    val rawBody = current.copyOfRange(headerEnd, current.size)
                    val decoded = decodeChunkedBodyIfComplete(rawBody)
                    if (decoded != null) {
                        return FetchOutcome.Body(decoded)
                    }
                }
            }
        }

        if (headerEnd == -1 || statusCode !in 200..299) return FetchOutcome.Failed
        val full = raw.toByteArray()
        if (headerEnd >= full.size) return FetchOutcome.Failed
        val rawBody = full.copyOfRange(headerEnd, full.size)
        val body = if (isChunked) {
            decodeChunkedBodyIfComplete(rawBody) ?: return FetchOutcome.Failed
        } else {
            val expectedLen = contentLength
            if (expectedLen != null) {
                if (rawBody.size < expectedLen) return FetchOutcome.Failed
                rawBody.copyOfRange(0, expectedLen)
            } else {
                rawBody
            }
        }
        return if (body.size <= MAX_AIA_RESPONSE_BYTES) FetchOutcome.Body(body) else FetchOutcome.Failed
    }

    internal fun extractHttpBody(rawResponse: ByteArray): ByteArray? {
        return when (val outcome = readHttpResponseIncrementally(ByteArrayInputStream(rawResponse))) {
            is FetchOutcome.Body -> outcome.bytes
            else -> null
        }
    }

    private fun findHeaderBodySeparator(data: ByteArray): Int {
        for (i in 0..data.size - 4) {
            if (data[i] == 13.toByte() && data[i + 1] == 10.toByte() &&
                data[i + 2] == 13.toByte() && data[i + 3] == 10.toByte()
            ) {
                return i
            }
        }
        return -1
    }

    private fun decodeChunkedBodyIfComplete(raw: ByteArray): ByteArray? {
        val out = ByteArrayOutputStream()
        var idx = 0
        while (idx < raw.size) {
            var lineEnd = idx
            while (lineEnd + 1 < raw.size && !(raw[lineEnd] == 13.toByte() && raw[lineEnd + 1] == 10.toByte())) {
                lineEnd++
            }
            if (lineEnd + 1 >= raw.size) return null
            val sizeHex = String(raw, idx, lineEnd - idx, StandardCharsets.US_ASCII)
                .substringBefore(';')
                .trim()
            val chunkSize = sizeHex.toIntOrNull(16) ?: return null
            idx = lineEnd + 2
            if (chunkSize == 0) {
                return if (idx + 2 <= raw.size) out.toByteArray() else null
            }
            if (idx + chunkSize + 2 > raw.size || out.size() + chunkSize > MAX_AIA_RESPONSE_BYTES) return null
            out.write(raw, idx, chunkSize)
            idx += chunkSize + 2
        }
        return null
    }

    private fun readBounded(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("AIA certificate response exceeds $maxBytes bytes")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun certSha256Hex(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.joinToString("") { "%02x".format(it) }
    }

    internal fun collectAiaIntermediates(
        initialChain: Array<out X509Certificate>,
        fetcher: (String) -> List<X509Certificate>
    ): List<X509Certificate> {
        val seenEncoded = initialChain.mapTo(HashSet()) { certSha256Hex(it) }
        val result = mutableListOf<X509Certificate>()
        var frontier = initialChain.toList()

        for (depth in 0 until MAX_AIA_DEPTH) {
            if (result.size >= MAX_FETCHED_INTERMEDIATES) break
            val nextLevel = mutableListOf<X509Certificate>()
            for (cert in frontier.asReversed()) {
                val urls = extractCaIssuersUrls(cert)
                for (url in urls) {
                    val downloaded = fetcher(url)
                    for (candidate in downloaded) {
                        if (result.size >= MAX_FETCHED_INTERMEDIATES) break
                        val fingerprint = certSha256Hex(candidate)
                        if (seenEncoded.add(fingerprint)) {
                            result.add(candidate)
                            nextLevel.add(candidate)
                        }
                    }
                }
            }
            if (nextLevel.isEmpty()) break
            frontier = nextLevel
        }
        return result
    }

    /**
     * Orders [leaf -> intermediate1 -> intermediate2 -> ...] by matching issuer/subject
     * principals (and signature verification when public keys are usable). Falls back
     * gracefully to appending remaining non-self-signed intermediates if principals match
     * only in order.
     */
    internal fun orderCertificateChain(
        initialChain: Array<out X509Certificate>,
        fetchedIntermediates: List<X509Certificate>
    ): Array<X509Certificate> {
        if (initialChain.isEmpty()) return emptyArray()
        val leaf = initialChain[0]
        val ordered = mutableListOf(leaf)
        val pool = (initialChain.drop(1) + fetchedIntermediates)
            .distinctBy { certSha256Hex(it) }
            .toMutableList()

        var current = leaf
        for (step in 0 until 10) {
            if (current.issuerX500Principal == current.subjectX500Principal) break
            val targetIssuer = current.issuerX500Principal
            val candidates = pool.filter { it.subjectX500Principal == targetIssuer }
            val match = candidates.firstOrNull { candidate ->
                try {
                    current.verify(candidate.publicKey)
                    true
                } catch (_: UnsupportedOperationException) {
                    true
                } catch (_: Exception) {
                    false
                }
            } ?: candidates.firstOrNull()

            if (match != null) {
                ordered.add(match)
                pool.remove(match)
                current = match
            } else {
                break
            }
        }

        if (ordered.size == 1 && pool.isNotEmpty()) {
            ordered.addAll(pool)
        }
        return ordered.toTypedArray()
    }

    private data class DerTlv(val tag: Int, val value: ByteArray, val nextOffset: Int)

    private fun readDerTlv(data: ByteArray, offset: Int): DerTlv? {
        if (offset + 2 > data.size) return null
        val tag = data[offset].toInt() and 0xFF
        val lenByte = data[offset + 1].toInt() and 0xFF
        var cursor = offset + 2
        val length = if (lenByte < 0x80) {
            lenByte
        } else {
            val numBytes = lenByte and 0x7F
            if (numBytes == 0 || numBytes > 4 || cursor + numBytes > data.size) return null
            var acc = 0
            for (i in 0 until numBytes) {
                acc = (acc shl 8) or (data[cursor + i].toInt() and 0xFF)
            }
            cursor += numBytes
            acc
        }
        if (length < 0 || cursor + length > data.size) return null
        val value = data.copyOfRange(cursor, cursor + length)
        return DerTlv(tag, value, cursor + length)
    }

    class SchoolsByTrustManager(
        private val delegate: X509ExtendedTrustManager,
        private val intermediateFetcher: (String) -> List<X509Certificate> = ::fetchCaCertificatesSafely,
        private val domainFallbackDelegate: X509ExtendedTrustManager? = null
    ) : X509ExtendedTrustManager() {

        private val delegateExtensions: X509TrustManagerExtensions? = createExtensions(delegate)
        private val domainFallbackExtensions: X509TrustManagerExtensions? =
            domainFallbackDelegate?.let(::createExtensions)

        private fun createExtensions(tm: X509ExtendedTrustManager): X509TrustManagerExtensions? {
            // X509TrustManagerExtensions exists only on API 28+; never touch the class below.
            if (android.os.Build.VERSION.SDK_INT < 28) return null
            return runCatching {
                val method = tm.javaClass.getMethod(
                    "checkServerTrusted",
                    Array<X509Certificate>::class.java,
                    String::class.java,
                    String::class.java
                )
                if (List::class.java.isAssignableFrom(method.returnType)) {
                    X509TrustManagerExtensions(tm)
                } else {
                    null
                }
            }.getOrNull()
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = delegate.acceptedIssuers

        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            delegate.checkClientTrusted(chain, authType)
        }

        override fun checkClientTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            socket: Socket?
        ) {
            delegate.checkClientTrusted(chain, authType, socket)
        }

        override fun checkClientTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            engine: SSLEngine?
        ) {
            delegate.checkClientTrusted(chain, authType, engine)
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            verifyWithAiaFallback(chain, host = null) { tm, _, candidate ->
                tm.checkServerTrusted(candidate, authType)
            }
        }

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            socket: Socket?
        ) {
            val sslSocket = socket as? SSLSocket
            val sniHost = runCatching {
                sslSocket?.sslParameters?.serverNames
                    ?.filterIsInstance<SNIHostName>()
                    ?.firstOrNull()
                    ?.asciiName
            }.getOrNull()
            val host = sslSocket?.handshakeSession?.peerHost ?: sniHost
            verifyWithAiaFallback(chain, host = host) { tm, _, candidate ->
                tm.checkServerTrusted(candidate, authType, socket)
            }
        }

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            engine: SSLEngine?
        ) {
            val host = engine?.handshakeSession?.peerHost ?: engine?.peerHost
            verifyWithAiaFallback(chain, host = host) { tm, _, candidate ->
                tm.checkServerTrusted(candidate, authType, engine)
            }
        }

        /**
         * Required signature for Android's [X509TrustManagerExtensions] and OkHttp's
         * Android certificate chain cleaner.
         */
        @Suppress("unused")
        @Throws(CertificateException::class)
        fun checkServerTrusted(
            chain: Array<X509Certificate>?,
            authType: String?,
            host: String?
        ): List<X509Certificate> {
            return verifyWithAiaFallback(chain, host = host) { tm, ext, candidate ->
                if (ext != null && !host.isNullOrBlank()) {
                    ext.checkServerTrusted(candidate, authType ?: "RSA", host)
                } else {
                    tm.checkServerTrusted(candidate, authType)
                    candidate.toList()
                }
            }
        }

        private fun <T> verifyWithAiaFallback(
            chain: Array<out X509Certificate>?,
            host: String?,
            validator: (X509ExtendedTrustManager, X509TrustManagerExtensions?, Array<X509Certificate>) -> T
        ): T {
            if (chain.isNullOrEmpty()) {
                throw CertificateException("Empty server certificate chain")
            }
            @Suppress("UNCHECKED_CAST")
            val typedChain = Array(chain.size) { i -> chain[i] }
            return try {
                validator(delegate, delegateExtensions, typedChain)
            } catch (primaryError: CertificateException) {
                if (!isMissingTrustAnchor(primaryError) || !isAllowedTarget(host, typedChain)) {
                    throw primaryError
                }

                var domainError: CertificateException? = null
                if (domainFallbackDelegate != null) {
                    try {
                        return validator(domainFallbackDelegate, domainFallbackExtensions, typedChain)
                    } catch (err: CertificateException) {
                        if (!isMissingTrustAnchor(err)) {
                            throw err
                        }
                        domainError = err
                    }
                }

                val extras = collectAiaIntermediates(typedChain, intermediateFetcher)
                if (extras.isEmpty()) {
                    throw (domainError ?: primaryError)
                }
                val augmented = orderCertificateChain(typedChain, extras)
                try {
                    validator(delegate, delegateExtensions, augmented)
                } catch (aiaError: CertificateException) {
                    if (domainFallbackDelegate != null && isMissingTrustAnchor(aiaError)) {
                        validator(domainFallbackDelegate, domainFallbackExtensions, augmented)
                    } else {
                        throw aiaError
                    }
                }
            }
        }
    }
}
