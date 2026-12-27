package by.schoolbypro.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.net.toUri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import by.schoolbypro.R
import by.schoolbypro.data.network.SchoolsByRemoteDataSourceImpl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import by.schoolbypro.ui.icons.AppIcons
import java.util.Locale
import androidx.compose.runtime.CompositionLocalProvider
import com.kyant.backdrop.backdrops.layerBackdrop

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
            val scheme = trimmed.substring(0, colonIndex).lowercase(Locale.ROOT)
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
    // Embedded credentials are never legitimate in app-opened links (and match the
    // news parser, which already drops them) — reject instead of leaking userinfo.
    if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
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
    val intent = Intent(Intent.ACTION_VIEW, normalized.toUri()).apply {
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

private fun isSchoolsByUrl(url: String): Boolean {
    val host = url.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT) ?: return false
    return host == "schools.by" || host.endsWith(".schools.by")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppBrowserDialog(
    title: String,
    url: String,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val safeUrl = remember(url) { sanitizeHttpUrl(url, requireHttps = true) }
    var progress by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf(false) }
    var sslBlocked by remember { mutableStateOf(false) }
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

    val appearance = by.schoolbypro.ui.theme.LocalAppearance.current
    val webViewBackgroundArgb = MaterialTheme.colorScheme.surface.toArgb()
    var dialogAppeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { dialogAppeared = true }
    val dialogProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (dialogAppeared) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) {
            androidx.compose.animation.core.tween(0)
        } else {
            AppleSprings.Transition
        },
        label = "browser_dialog_materialize"
    )
    val dialogShape = remember { RoundedCornerShape(26.dp) }
    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(
            LocalGlassContentBackdrop provides null,
            LocalAmbientBackdrop provides null,
            LocalGlassChromeHaze provides null
        ) {
        GlassCard(
            cornerRadius = 26.dp,
            containerColor = MaterialTheme.colorScheme.surface.copy(
                alpha = resolveDialogSurfaceAlpha(
                    isDark = appearance.isDark,
                    reduceTransparency = appearance.reduceTransparency,
                    increaseContrast = appearance.increaseContrast
                )
            ),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .height(560.dp)
                .graphicsLayer {
                    val s = 0.92f + 0.08f * dialogProgress
                    scaleX = s
                    scaleY = s
                    alpha = dialogProgress
                }
                .liquidGlassRim(dialogShape, appearance.isDark, intensity = rimIntensity * 0.7f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val headerFill = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                val headerBackdrop =
                    rememberFilledLayerBackdrop(MaterialTheme.colorScheme.surface)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .layerBackdrop(headerBackdrop)
                            .background(headerFill)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        LiquidGlassIconButton(
                            onClick = { openExternalUrl(context, safeUrl) },
                            icon = AppIcons.OpenInNew,
                            contentDescription = safeUrl,
                            backdrop = headerBackdrop,
                            modifier = Modifier.testTag("browser_open_external_button")
                        )
                        LiquidGlassIconButton(
                            onClick = onDismiss,
                            icon = AppIcons.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            backdrop = headerBackdrop,
                            modifier = Modifier.testTag("browser_close_button")
                        )
                    }
                }

                AppleGroupedDivider(insetStart = 0.dp, insetEnd = 0.dp)

                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        strokeCap = StrokeCap.Round
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            val safeCtx = ctx.findActivity() ?: ctx
                            WebView(safeCtx).apply {
                                webViewRef = this
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                                // JavaScript is required by the schools.by captcha page. Any
                                // navigation away from schools.by is handed to the browser.
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                // Render at device width: without a wide viewport the
                                // page laid out wider than the screen on phones.
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                // Opaque theme-matched background so the first paint
                                // never flashes black while the page loads.
                                setBackgroundColor(webViewBackgroundArgb)
                                if (isSchoolsByUrl(safeUrl)) {
                                    settings.userAgentString = SchoolsByRemoteDataSourceImpl.SCHOOLS_BY_USER_AGENT
                                }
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
                                        sslBlocked = true
                                        handler?.cancel()
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            loadError = true
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?
                                    ) {
                                        if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 500) {
                                            loadError = true
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val target = request?.url?.toString().orEmpty()
                                        val upgraded = sanitizeHttpUrl(target, requireHttps = true) ?: return true
                                        // Keep only school pages inside the sandboxed WebView;
                                        // everything else opens in the user's browser.
                                        if (!isSchoolsByUrl(upgraded)) {
                                            openExternalUrl(context, upgraded)
                                            return true
                                        }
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

                    if (sslBlocked || loadError) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(20.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (sslBlocked) {
                                    stringResource(R.string.captcha_ssl_blocked)
                                } else {
                                    stringResource(R.string.browser_load_error)
                                },
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            ApplePrimaryCapsuleButton(
                                text = stringResource(R.string.common_retry),
                                onClick = {
                                    sslBlocked = false
                                    loadError = false
                                    webViewRef?.reload()
                                },
                                modifier = Modifier.testTag("browser_retry_button")
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
