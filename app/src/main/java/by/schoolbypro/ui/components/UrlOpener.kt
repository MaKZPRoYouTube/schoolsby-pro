package by.schoolbypro.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import by.schoolbypro.R
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private val PORT_PREFIX_REGEX = Regex("^\\d+(?:$|[/\\?#]).*")

internal fun sanitizeHttpUrl(rawUrl: String, requireHttps: Boolean = false): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isISOControl() }) return null

    val colonIndex = trimmed.indexOf(':')
    val firstDelimiter = trimmed.indexOfAny(charArrayOf('/', '?', '#'))
    if (colonIndex > 0 && (firstDelimiter == -1 || colonIndex < firstDelimiter)) {
        val afterColon = trimmed.substring(colonIndex + 1)
        val looksLikePort = PORT_PREFIX_REGEX.matches(afterColon)
        if (!looksLikePort) {
            val scheme = trimmed.substring(0, colonIndex).lowercase()
            if (scheme != "https" && scheme != "http") {
                return null
            }
        }
    }

    val candidate = when {
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.startsWith("http://", ignoreCase = true) ->
            if (requireHttps) "https://" + trimmed.substring(7) else trimmed
        trimmed.startsWith("//") -> "https:$trimmed"
        else -> "https://$trimmed"
    }

    val parsed = candidate.toHttpUrlOrNull() ?: return null
    if (parsed.host.isBlank()) return null
    if (requireHttps && !parsed.isHttps) return null
    return parsed.toString()
}

fun openExternalUrl(
    context: Context,
    rawUrl: String,
    onFallbackInApp: (() -> Unit)? = null
) {
    val normalized = sanitizeHttpUrl(rawUrl, requireHttps = false) ?: return

    val activity = context.findActivity()
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        if (activity == null) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    val launched = runCatching {
        (activity ?: context).startActivity(intent)
        true
    }.getOrDefault(false)

    if (!launched) {
        if (onFallbackInApp != null) {
            onFallbackInApp()
        } else {
            Toast.makeText(context, normalized, Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun InAppBrowserDialog(
    title: String,
    url: String,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val safeUrl = remember(url) { sanitizeHttpUrl(url, requireHttps = true) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(safeUrl) {
        if (safeUrl == null) {
            onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    if (safeUrl == null) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .height(560.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { openExternalUrl(context, safeUrl) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = safeUrl,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    AndroidView(
                        factory = { ctx ->
                            val safeCtx = ctx.findActivity() ?: ctx
                            WebView(safeCtx).apply {
                                webViewRef = this
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        progress = newProgress
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: android.webkit.SslErrorHandler?,
                                        error: android.net.http.SslError?
                                    ) {
                                        handler?.cancel()
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val target = request?.url?.toString().orEmpty()
                                        val upgraded = sanitizeHttpUrl(target, requireHttps = true) ?: return true
                                        if (!target.startsWith("https://", ignoreCase = true)) {
                                            view?.loadUrl(upgraded)
                                            return true
                                        }
                                        return false
                                    }
                                }
                                loadUrl(safeUrl)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
