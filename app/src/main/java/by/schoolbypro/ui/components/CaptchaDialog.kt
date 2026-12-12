package by.schoolbypro.ui.components

import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import by.schoolbypro.SchoolByApplication
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun sanitizeSchoolsByHttpsUrl(rawUrl: String): String? {
    val candidate = rawUrl.trim().let {
        if (it.startsWith("http://", ignoreCase = true)) {
            "https://" + it.substring(7)
        } else {
            it
        }
    }
    val parsed = candidate.toHttpUrlOrNull() ?: return null
    val host = parsed.host.lowercase()
    val allowedHost = host == "schools.by" || host.endsWith(".schools.by")
    return if (parsed.isHttps && allowedHost) parsed.toString() else null
}

@Composable
fun CaptchaDialog(
    captchaUrl: String,
    onSolved: () -> Unit,
    onDismiss: () -> Unit
) {
    val storage = SchoolByApplication.instance.sessionStorage
    val safeCaptchaUrl = remember(captchaUrl) { sanitizeSchoolsByHttpsUrl(captchaUrl) }
    var solvedCalled by remember { mutableStateOf(false) }
    var sslBlocked by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(safeCaptchaUrl) {
        if (safeCaptchaUrl == null) {
            onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    if (safeCaptchaUrl == null) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .height(480.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.padding(4.dp))
                    Text(
                        text = "Проверка безопасности (Капча)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        sslBlocked = false
                        webViewRef?.reload()
                    }) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Обновить",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Закрыть",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Text(
                    text = if (sslBlocked) {
                        "Соединение заблокировано из-за ошибки проверки SSL-сертификата."
                    } else {
                        "schools.by запросил подтверждение. Введите проверочный код с картинки ниже:"
                    },
                    fontSize = 13.sp,
                    color = if (sslBlocked) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )

                // WebView Container
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    AndroidView(
                        factory = { context ->
                            WebView(context.findActivity() ?: context).apply {
                                webViewRef = this
                                val cookieManager = CookieManager.getInstance()
                                cookieManager.setAcceptCookie(true)
                                cookieManager.setAcceptThirdPartyCookies(this, false)

                                // Inject session cookies only for validated HTTPS schools.by URL
                                storage.getSessionCookie()?.let { sessionVal ->
                                    cookieManager.setCookie(
                                        safeCaptchaUrl,
                                        "sessionid=$sessionVal; Domain=.schools.by; Path=/; Secure"
                                    )
                                }
                                storage.getCsrfToken()?.let { csrfVal ->
                                    cookieManager.setCookie(
                                        safeCaptchaUrl,
                                        "csrftoken=$csrfVal; Domain=.schools.by; Path=/; Secure"
                                    )
                                }
                                cookieManager.flush()

                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                settings.userAgentString =
                                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

                                webViewClient = object : WebViewClient() {
                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: android.webkit.SslErrorHandler?,
                                        error: android.net.http.SslError?
                                    ) {
                                        sslBlocked = true
                                        handler?.cancel()
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val targetUrl = request?.url?.toString().orEmpty()
                                        val upgraded = sanitizeSchoolsByHttpsUrl(targetUrl) ?: return true
                                        if (!targetUrl.startsWith("https://", ignoreCase = true)) {
                                            view?.loadUrl(upgraded)
                                            return true
                                        }
                                        return false
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        val verifiedUrl = url?.let(::sanitizeSchoolsByHttpsUrl)
                                        if (!solvedCalled && !sslBlocked && verifiedUrl != null && !verifiedUrl.contains("/captcha/")) {
                                            // Captcha successfully passed!
                                            solvedCalled = true
                                            SchoolByApplication.instance.cookieJar.updateCookiesFromWeb(verifiedUrl)
                                            onSolved()
                                        }
                                    }
                                }

                                loadUrl(safeCaptchaUrl)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}
