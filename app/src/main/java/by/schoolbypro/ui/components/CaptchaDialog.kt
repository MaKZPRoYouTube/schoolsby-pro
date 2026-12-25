package by.schoolbypro.ui.components

import android.annotation.SuppressLint

import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import by.schoolbypro.R
import by.schoolbypro.data.network.SchoolsByRemoteDataSourceImpl
import by.schoolbypro.data.security.SessionStorage
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import by.schoolbypro.ui.icons.AppIcons
import java.util.Locale
import androidx.compose.runtime.CompositionLocalProvider
import com.kyant.backdrop.backdrops.layerBackdrop

internal fun sanitizeSchoolsByHttpsUrl(rawUrl: String): String? {
    val candidate = rawUrl.trim().let {
        if (it.startsWith("http://", ignoreCase = true)) {
            "https://" + it.substring(7)
        } else {
            it
        }
    }
    val parsed = candidate.toHttpUrlOrNull() ?: return null
    val host = parsed.host.lowercase(Locale.ROOT)
    val allowedHost = host == "schools.by" || host.endsWith(".schools.by")
    return if (parsed.isHttps && allowedHost) parsed.toString() else null
}

/**
 * Decides whether a finished WebView page proves the human solved the captcha.
 * A pupil page is proof on its own; any other page needs both: no challenge
 * markers and positive authentication markers (logout/pupil link). Captcha and
 * login pages never count, and absence of markers alone is not proof.
 */
internal fun isCaptchaSolvedPage(
    verifiedUrl: String?,
    hasChallengeMarkers: Boolean,
    hasAuthMarkers: Boolean
): Boolean {
    val url = verifiedUrl?.lowercase(Locale.ROOT) ?: return false
    if (url.contains("/captcha")) return false
    if (url.contains("/pupil/")) return !hasChallengeMarkers
    if (url.contains("/login")) return false
    return !hasChallengeMarkers && hasAuthMarkers
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CaptchaDialog(
    captchaUrl: String,
    sessionStorage: SessionStorage,
    onSyncCookies: (String) -> Unit,
    onSolved: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val safeCaptchaUrl = remember(captchaUrl) { sanitizeSchoolsByHttpsUrl(captchaUrl) }
    var solvedCalled by remember { mutableStateOf(false) }
    var sslBlocked by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var requestedUrl by remember { mutableStateOf(safeCaptchaUrl) }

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

    // Materialize entrance: glass scales/fades in from the tapped action area.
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
        label = "captcha_dialog_materialize"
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
                .fillMaxWidth(0.92f)
                .height(508.dp)
                .graphicsLayer {
                    val s = 0.92f + 0.08f * dialogProgress
                    scaleX = s
                    scaleY = s
                    alpha = dialogProgress
                }
                .liquidGlassRim(dialogShape, appearance.isDark, intensity = rimIntensity * 0.7f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Apple Frosted Header with dialog-window-local Backdrop for buttons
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
                            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            AppIcons.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.padding(4.dp))
                        Text(
                            text = stringResource(R.string.captcha_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        LiquidGlassIconButton(
                            onClick = {
                                sslBlocked = false
                                loadError = false
                                webViewRef?.reload()
                            },
                            icon = AppIcons.Refresh,
                            contentDescription = stringResource(R.string.common_refresh),
                            backdrop = headerBackdrop,
                            modifier = Modifier.testTag("captcha_refresh_button")
                        )
                        LiquidGlassIconButton(
                            onClick = onDismiss,
                            icon = AppIcons.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            backdrop = headerBackdrop,
                            modifier = Modifier.testTag("captcha_close_button")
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

                Text(
                    text = when {
                        sslBlocked -> stringResource(R.string.captcha_ssl_blocked)
                        loadError -> stringResource(R.string.captcha_load_error)
                        else -> stringResource(R.string.captcha_instruction)
                    },
                    fontSize = 13.sp,
                    color = if (sslBlocked || loadError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )

                // Concentric WebView Container (26.dp - 12.dp = 14.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    AndroidView(
                        factory = { context ->
                            WebView(context.findActivity() ?: context).apply {
                                webViewRef = this
                                val cookieManager = CookieManager.getInstance()
                                cookieManager.setAcceptCookie(true)
                                cookieManager.setAcceptThirdPartyCookies(this, false)

                                // Inject session cookies only for validated HTTPS schools.by URL
                                sessionStorage.getSessionCookie()?.let { sessionVal ->
                                    cookieManager.setCookie(
                                        safeCaptchaUrl,
                                        "sessionid=$sessionVal; Domain=.schools.by; Path=/; Secure"
                                    )
                                }
                                sessionStorage.getCsrfToken()?.let { csrfVal ->
                                    cookieManager.setCookie(
                                        safeCaptchaUrl,
                                        "csrftoken=$csrfVal; Domain=.schools.by; Path=/; Secure"
                                    )
                                }
                                cookieManager.flush()

                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                // A cached challenge page could replay an expired captcha instead of
                                // the fresh one the portal expects.
                                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                setBackgroundColor(webViewBackgroundArgb)
                                settings.userAgentString = SchoolsByRemoteDataSourceImpl.SCHOOLS_BY_USER_AGENT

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
                                        if (solvedCalled || sslBlocked || loadError || verifiedUrl == null) return
                                        val lowerVerified = verifiedUrl.lowercase(Locale.ROOT)
                                        if (lowerVerified.contains("/captcha") || lowerVerified.contains("/login")) {
                                            return
                                        }
                                        // Every other page — including /pupil/ — must pass the JS
                                        // challenge/auth marker check below; the URL alone is not
                                        // proof, otherwise a pupil page still showing the captcha
                                        // overlay would falsely report "solved" and re-trigger login.
                                        if (view != null) {
                                            // Solved requires positive proof of an authenticated page:
                                            // no challenge markers AND a logout/pupil link present.
                                            // Absence of markers alone (home, login, error pages) is not proof.
                                            // JS returns "<challenge>|<auth>" flags parsed by Kotlin.
                                            val jsCheck = """
                                                (function() {
                                                    var h = (document.documentElement ? document.documentElement.innerHTML : '').toLowerCase();
                                                    var hasChallenge = h.indexOf('captcha_response') >= 0 ||
                                                        h.indexOf('captcha_wrapper') >= 0 ||
                                                        h.indexOf('id_captcha') >= 0 ||
                                                        h.indexOf('g-recaptcha') >= 0 ||
                                                        h.indexOf('smart-captcha') >= 0 ||
                                                        h.indexOf('cf-challenge') >= 0 ||
                                                        h.indexOf('challenge-form') >= 0;
                                                    var hasAuth = document.querySelector('a[href*="/logout"], a[href*="/pupil/"]') !== null;
                                                    return (hasChallenge ? '1' : '0') + '|' + (hasAuth ? '1' : '0');
                                                })();
                                            """.trimIndent()
                                            view.evaluateJavascript(jsCheck) { raw ->
                                                val cleaned = raw?.trim()?.trim('"').orEmpty()
                                                val parts = cleaned.split("|")
                                                val hasChallenge = parts.getOrNull(0) == "1"
                                                val hasAuth = parts.getOrNull(1) == "1"
                                                if (!solvedCalled && !sslBlocked && !loadError &&
                                                    isCaptchaSolvedPage(verifiedUrl, hasChallenge, hasAuth)
                                                ) {
                                                    solvedCalled = true
                                                    onSyncCookies(verifiedUrl)
                                                    onSolved(verifiedUrl)
                                                }
                                            }
                                        }
                                    }
                                }

                                loadUrl(safeCaptchaUrl)
                            }
                        },
                        update = { view ->
                            // Reload when the caller supplies a new captcha URL while the dialog
                            // is still open (factory only runs once). Never reload after solving.
                            if (!solvedCalled && safeCaptchaUrl != requestedUrl) {
                                requestedUrl = safeCaptchaUrl
                                view.loadUrl(safeCaptchaUrl)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (loadError && !sslBlocked) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(20.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.captcha_load_error),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            ApplePrimaryCapsuleButton(
                                text = stringResource(R.string.common_retry),
                                onClick = {
                                    loadError = false
                                    webViewRef?.reload()
                                },
                                modifier = Modifier.testTag("captcha_retry_button")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
        }
    }
}

/**
 * Passive "security check needed" banner. Shown instead of an automatic captcha dialog
 * after a background sync, so opening the app never interrupts the user. Tapping
 * "Verify" opens the same human-solved [CaptchaDialog] used after an explicit action.
 */
@Composable
fun VerificationNeededBanner(
    onVerify: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        cornerRadius = 20.dp,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("verification_needed_banner")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.verification_needed_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.verification_needed_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            AppleTintedCapsuleButton(
                text = stringResource(R.string.verification_needed_action),
                onClick = onVerify,
                modifier = Modifier.testTag("verification_needed_action")
            )
        }
    }
}
