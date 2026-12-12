package by.schoolbypro.data.network

import android.net.http.X509TrustManagerExtensions
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateFactory
import java.security.cert.CertificateNotYetValidException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection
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
    private const val MAX_FETCHED_INTERMEDIATES = 6
    private const val MAX_AIA_RESPONSE_BYTES = 64 * 1024
    private const val AIA_TIMEOUT_MS = 5_000
    private const val MAX_CACHE_ENTRIES = 32

    private val intermediateCache = ConcurrentHashMap<String, List<X509Certificate>>()

    fun createPlatformTrustManager(): X509ExtendedTrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        return factory.trustManagers
            .filterIsInstance<X509ExtendedTrustManager>()
            .firstOrNull()
            ?: throw IllegalStateException("Platform X509ExtendedTrustManager is unavailable")
    }

    fun createSchoolsByTrustManager(
        delegate: X509ExtendedTrustManager = createPlatformTrustManager(),
        intermediateFetcher: (String) -> List<X509Certificate> = ::fetchCaCertificatesSafely
    ): SchoolsByTrustManager {
        return SchoolsByTrustManager(delegate, intermediateFetcher)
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
        val hasCertPathError = chain.any { it is CertPathValidatorException || it is CertificateException }
        val hasPeerUnverified = chain.any { it is SSLPeerUnverifiedException }
        val hasHandshake = chain.any { it is SSLHandshakeException }

        return when {
            hasExpired || hasNotYetValid -> IOException(
                "Срок действия SSL-сертификата schools.by не совпадает с датой на устройстве. Проверьте системные дату и время.",
                error
            )
            hasCertPathError || hasPeerUnverified || hasHandshake -> IOException(
                "Не удалось подтвердить подлинность SSL-сертификата schools.by. Проверьте дату на устройстве, настройки VPN или прокси.",
                error
            )
            else -> null
        }
    }

    internal fun isMissingTrustAnchor(error: Throwable): Boolean {
        return generateSequence(error) { it.cause }.take(10).any { cause ->
            cause is CertPathValidatorException ||
                (cause is CertificateException && cause.message?.contains("Trust anchor", ignoreCase = true) == true)
        }
    }

    internal fun isAllowedTarget(host: String?, chain: Array<out X509Certificate>): Boolean {
        val normalizedHost = host?.trim()?.lowercase()?.trimEnd('.')
        if (!normalizedHost.isNullOrBlank() && !isIpLiteral(normalizedHost)) {
            return SchoolsByRemoteDataSourceImpl.isAllowedSchoolsByHost(normalizedHost)
        }
        val leaf = chain.firstOrNull() ?: return false
        val sanDnsNames = runCatching {
            leaf.subjectAlternativeNames
                ?.filter { it.size >= 2 && it[0] == 2 }
                ?.mapNotNull { it[1]?.toString()?.lowercase()?.trimEnd('.') }
                .orEmpty()
        }.getOrDefault(emptyList())

        return sanDnsNames.any { dns ->
            dns == "schools.by" || dns == "*.schools.by" || dns.endsWith(".schools.by")
        }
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
        val scheme = parsed.scheme.lowercase()
        if (scheme != "http" && scheme != "https") return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        val allowedPort = when (scheme) {
            "https" -> parsed.port == 443
            "http" -> parsed.port == 80
            else -> false
        }
        if (!allowedPort) return false

        val host = parsed.host.lowercase()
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
        }
        val raw = addr.address
        if (raw.size == 4) {
            val b0 = raw[0].toInt() and 0xFF
            val b1 = raw[1].toInt() and 0xFF
            // 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 169.254.0.0/16, 192.0.0.0/24, 198.18.0.0/15, 224.0.0.0/4+
            if (b0 == 0 || b0 == 10 || b0 == 127) return false
            if (b0 == 100 && b1 in 64..127) return false
            if (b0 == 169 && b1 == 254) return false
            if (b0 == 172 && b1 in 16..31) return false
            if (b0 == 192 && b1 == 168) return false
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return false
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

        val parsed = rawUrl.toHttpUrlOrNull() ?: return emptyList()
        val addresses = runCatching { InetAddress.getAllByName(parsed.host) }.getOrNull() ?: return emptyList()
        val publicAddress = addresses.firstOrNull(::isPublicRoutableAddress) ?: return emptyList()

        // Try HTTPS first (or direct HTTPS if scheme is already https)
        val httpsUrl = if (parsed.isHttps) rawUrl else "https://" + rawUrl.removePrefix("http://")
        var bytes = downloadBytesOverHttps(httpsUrl)
        if (bytes == null && !parsed.isHttps) {
            // Standard RFC 5280 AIA caIssuers endpoints are commonly HTTP-only (port 80)
            bytes = downloadBytesOverPublicPort80(parsed.host, parsed.encodedPath + (parsed.encodedQuery?.let { "?$it" } ?: ""), publicAddress)
        }
        if (bytes == null || bytes.isEmpty()) return emptyList()

        val certs = runCatching {
            val cf = CertificateFactory.getInstance("X.509")
            cf.generateCertificates(ByteArrayInputStream(bytes))
                .filterIsInstance<X509Certificate>()
                .filter { it.basicConstraints >= 0 } // Only accept CA certificates
        }.getOrDefault(emptyList())

        if (certs.isNotEmpty()) {
            if (intermediateCache.size >= MAX_CACHE_ENTRIES) {
                intermediateCache.clear()
            }
            intermediateCache[rawUrl] = certs
        }
        return certs
    }

    private fun downloadBytesOverHttps(httpsUrl: String): ByteArray? {
        return runCatching {
            val conn = (URL(httpsUrl).openConnection() as HttpsURLConnection).apply {
                connectTimeout = AIA_TIMEOUT_MS
                readTimeout = AIA_TIMEOUT_MS
                instanceFollowRedirects = false
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode !in 200..299) return null
                readBounded(conn.inputStream, MAX_AIA_RESPONSE_BYTES)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun downloadBytesOverPublicPort80(
        host: String,
        pathAndQuery: String,
        address: InetAddress
    ): ByteArray? {
        return runCatching {
            val safePath = pathAndQuery.ifBlank { "/" }
            if (safePath.any { it.isISOControl() }) return null
            Socket().use { socket ->
                socket.soTimeout = AIA_TIMEOUT_MS
                socket.connect(InetSocketAddress(address, 80), AIA_TIMEOUT_MS)
                val out = socket.getOutputStream()
                val req = "GET $safePath HTTP/1.1\r\nHost: $host\r\nConnection: close\r\nUser-Agent: Scholar-AIA\r\n\r\n"
                out.write(req.toByteArray(StandardCharsets.US_ASCII))
                out.flush()

                val rawResponse = readBounded(socket.getInputStream(), MAX_AIA_RESPONSE_BYTES + 8192)
                extractHttpBody(rawResponse)
            }
        }.getOrNull()
    }

    internal fun extractHttpBody(rawResponse: ByteArray): ByteArray? {
        val separator = findHeaderBodySeparator(rawResponse) ?: return null
        val headerText = String(rawResponse, 0, separator, StandardCharsets.ISO_8859_1)
        val lines = headerText.split("\r\n")
        val statusLine = lines.firstOrNull() ?: return null
        val statusCode = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: return null
        if (statusCode !in 200..299) return null

        val bodyStart = separator + 4
        if (bodyStart >= rawResponse.size) return null
        val isChunked = lines.any {
            it.startsWith("Transfer-Encoding:", ignoreCase = true) && it.contains("chunked", ignoreCase = true)
        }
        val rawBody = rawResponse.copyOfRange(bodyStart, rawResponse.size)
        return if (isChunked) decodeChunkedBody(rawBody) else rawBody
    }

    private fun findHeaderBodySeparator(data: ByteArray): Int? {
        for (i in 0..data.size - 4) {
            if (data[i] == 13.toByte() && data[i + 1] == 10.toByte() &&
                data[i + 2] == 13.toByte() && data[i + 3] == 10.toByte()
            ) {
                return i
            }
        }
        return null
    }

    private fun decodeChunkedBody(raw: ByteArray): ByteArray? {
        val out = ByteArrayOutputStream()
        var idx = 0
        while (idx < raw.size) {
            var lineEnd = idx
            while (lineEnd + 1 < raw.size && !(raw[lineEnd] == 13.toByte() && raw[lineEnd + 1] == 10.toByte())) {
                lineEnd++
            }
            if (lineEnd + 1 >= raw.size) break
            val sizeHex = String(raw, idx, lineEnd - idx, StandardCharsets.US_ASCII)
                .substringBefore(';')
                .trim()
            val chunkSize = sizeHex.toIntOrNull(16) ?: return null
            idx = lineEnd + 2
            if (chunkSize == 0) break
            if (idx + chunkSize > raw.size || out.size() + chunkSize > MAX_AIA_RESPONSE_BYTES) return null
            out.write(raw, idx, chunkSize)
            idx += chunkSize + 2
        }
        return out.toByteArray()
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

    internal fun collectAiaIntermediates(
        initialChain: Array<out X509Certificate>,
        fetcher: (String) -> List<X509Certificate>
    ): List<X509Certificate> {
        val seenEncoded = initialChain.mapTo(HashSet()) { it.encoded.contentHashCode() }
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
                        val hash = candidate.encoded.contentHashCode()
                        if (seenEncoded.add(hash)) {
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
        private val intermediateFetcher: (String) -> List<X509Certificate> = ::fetchCaCertificatesSafely
    ) : X509ExtendedTrustManager() {

        private val delegateExtensions: X509TrustManagerExtensions? = runCatching {
            val method = delegate.javaClass.getMethod(
                "checkServerTrusted",
                Array<X509Certificate>::class.java,
                String::class.java,
                String::class.java
            )
            if (List::class.java.isAssignableFrom(method.returnType)) {
                X509TrustManagerExtensions(delegate)
            } else {
                null
            }
        }.getOrNull()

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
            verifyWithAiaFallback(chain, host = null) { candidate ->
                delegate.checkServerTrusted(candidate, authType)
            }
        }

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            socket: Socket?
        ) {
            val host = (socket as? SSLSocket)?.handshakeSession?.peerHost
            verifyWithAiaFallback(chain, host = host) { candidate ->
                delegate.checkServerTrusted(candidate, authType, socket)
            }
        }

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            engine: SSLEngine?
        ) {
            val host = engine?.handshakeSession?.peerHost ?: engine?.peerHost
            verifyWithAiaFallback(chain, host = host) { candidate ->
                delegate.checkServerTrusted(candidate, authType, engine)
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
            return verifyWithAiaFallback(chain, host = host) { candidate ->
                val ext = delegateExtensions
                if (ext != null && !host.isNullOrBlank()) {
                    ext.checkServerTrusted(candidate, authType ?: "RSA", host)
                } else {
                    delegate.checkServerTrusted(candidate, authType)
                    candidate.toList()
                }
            }
        }

        private fun <T> verifyWithAiaFallback(
            chain: Array<out X509Certificate>?,
            host: String?,
            validator: (Array<X509Certificate>) -> T
        ): T {
            if (chain.isNullOrEmpty()) {
                throw CertificateException("Empty server certificate chain")
            }
            @Suppress("UNCHECKED_CAST")
            val typedChain = Array(chain.size) { i -> chain[i] }
            return try {
                validator(typedChain)
            } catch (primaryError: CertificateException) {
                if (!isMissingTrustAnchor(primaryError) || !isAllowedTarget(host, typedChain)) {
                    throw primaryError
                }
                val extras = collectAiaIntermediates(typedChain, intermediateFetcher)
                if (extras.isEmpty()) {
                    throw primaryError
                }
                val augmented = (typedChain.toList() + extras).toTypedArray()
                validator(augmented)
            }
        }
    }
}
