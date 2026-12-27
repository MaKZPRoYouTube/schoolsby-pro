package by.schoolbypro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import by.schoolbypro.R
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.ui.components.AppleLargeTitleHeader
import by.schoolbypro.ui.components.CaptchaDialog
import by.schoolbypro.ui.components.EmptyStateIllustrationCard
import by.schoolbypro.ui.components.GlassCard
import by.schoolbypro.ui.components.LiquidGlassIconButton
import by.schoolbypro.ui.components.LiquidGlassPullIndicator
import by.schoolbypro.ui.components.LiquidGlassTopBar
import by.schoolbypro.ui.components.LiquidGlassTopTitlePill
import by.schoolbypro.ui.components.VerificationNeededBanner
import by.schoolbypro.ui.components.openExternalUrl
import by.schoolbypro.ui.components.rememberFilledLayerBackdrop
import by.schoolbypro.ui.components.rememberHeaderCollapseFraction
import by.schoolbypro.ui.components.rememberTopBarFallbackClearance
import by.schoolbypro.ui.components.sanitizeHttpUrl
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.InterFontFamily
import by.schoolbypro.ui.theme.withTabularNumerals
import by.schoolbypro.ui.viewmodel.NewsViewModel
import by.schoolbypro.ui.icons.AppIcons
import androidx.compose.runtime.CompositionLocalProvider
import by.schoolbypro.ui.components.LocalAmbientBackdrop
import by.schoolbypro.ui.components.LocalGlassContentBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import okhttp3.HttpUrl.Companion.toHttpUrl

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(
    viewModel: NewsViewModel,
    sessionStorage: SessionStorage,
    onSyncCookies: (String) -> Unit,
    onBack: () -> Unit
) {
    val news by viewModel.news.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    uiState.captchaUrl?.takeIf { uiState.showCaptchaDialog }?.let { captchaUrl ->
        CaptchaDialog(
            captchaUrl = captchaUrl,
            sessionStorage = sessionStorage,
            onSyncCookies = onSyncCookies,
            onSolved = { viewModel.onCaptchaSolved(it) },
            onDismiss = { viewModel.dismissCaptcha() }
        )
    }

    val context = LocalContext.current
    val appearance = LocalAppearance.current
    val density = LocalUiDensity.current
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fallbackTopClearance = rememberTopBarFallbackClearance(56.dp)
    var topBarHeight by remember { mutableStateOf(fallbackTopClearance) }
    val listState = rememberLazyListState()
    val pullRefreshState = rememberPullToRefreshState()
    val topBarHaze = remember { HazeState() }
    val collapseFraction = rememberHeaderCollapseFraction(listState)
    val bgColor = MaterialTheme.colorScheme.background
    val accentTint = MaterialTheme.colorScheme.primary
    val newsLayerBackdrop = rememberFilledLayerBackdrop(bgColor)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to accentTint.copy(alpha = if (appearance.isDark) 0.14f else 0.08f),
                            0.32f to Color.Transparent
                        )
                    )
                )
            }
            // NOTE: no input consumption on the root. A previous consume-all
            // pointerInput made every button in this screen dead and the list
            // stick at its edges (the consuming layer sat in Main pass above
            // buttons and the scrollable, eating taps and edge overscroll).
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (news.isEmpty()) {
                Box(
                    modifier = Modifier
                        .layerBackdrop(newsLayerBackdrop)
                        .widthIn(max = 640.dp)
                        .fillMaxSize()
                        .align(Alignment.TopCenter)
                        .padding(
                            start = density.horizontalPadding,
                            end = density.horizontalPadding,
                            top = topBarHeight,
                            bottom = navBottomPadding
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = density.sectionSpacing),
                        verticalArrangement = Arrangement.spacedBy(density.sectionSpacing)
                    ) {
                        if (uiState.verificationNeeded) {
                            VerificationNeededBanner(onVerify = { viewModel.requestVerification() })
                        }
                        uiState.errorRes?.let { NewsErrorCard(it) }
                        EmptyStateIllustrationCard(
                            imageRes = R.drawable.img_empty_news_1797074169106,
                            isLoading = uiState.isRefreshing,
                            title = stringResource(if (uiState.isRefreshing) R.string.news_loading else R.string.empty_news_title),
                            subtitle = stringResource(R.string.empty_news_subtitle),
                            actionLabel = stringResource(R.string.common_refresh),
                            onAction = { viewModel.refresh() }
                        )
                    }
                }
            } else {
                PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = { viewModel.refresh() },
                    modifier = Modifier.fillMaxSize(),
                    state = pullRefreshState,
                    indicator = {
                        LiquidGlassPullIndicator(
                            state = pullRefreshState,
                            isRefreshing = uiState.isRefreshing,
                            backdrop = newsLayerBackdrop,
                            hazeState = topBarHaze
                        )
                    }
                ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .layerBackdrop(newsLayerBackdrop)
                        .hazeSource(topBarHaze)
                        .widthIn(max = 640.dp)
                        .fillMaxSize()
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(
                        start = density.horizontalPadding,
                        end = density.horizontalPadding,
                        top = topBarHeight + 2.dp,
                        bottom = 24.dp + navBottomPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(density.sectionSpacing)
                ) {
                    item(key = "large_title") {
                        AppleLargeTitleHeader(
                            title = stringResource(R.string.home_news_btn),
                            collapseFraction = collapseFraction
                        )
                    }

                    if (uiState.verificationNeeded) {
                        item(key = "verification_banner") {
                            VerificationNeededBanner(onVerify = { viewModel.requestVerification() })
                        }
                    }

                    uiState.errorRes?.let { errorRes ->
                        item(key = "news_error") { NewsErrorCard(errorRes) }
                    }

                    items(news, key = { "article:${it.id}" }) { item ->
                        GlassCard(
                            modifier = if (appearance.reduceMotion) Modifier else Modifier.animateItem()
                        ) {
                            Column(modifier = Modifier.padding(density.cardPadding)) {
                                if (!item.date.isNullOrBlank()) {
                                    Text(
                                        text = item.date,
                                        style = MaterialTheme.typography.labelMedium.withTabularNumerals(),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                Text(
                                    text = item.title.ifBlank { stringResource(R.string.home_news_btn) },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (item.snippet.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = item.snippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val destination = remember(item.url) {
                                    item.url?.let { sanitizeHttpUrl(it, requireHttps = true)?.toHttpUrl() }
                                }
                                if (destination != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable(
                                                onClick = { openExternalUrl(context, destination.toString()) },
                                                role = androidx.compose.ui.semantics.Role.Button
                                            ),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.11f))
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = destination.host,
                                                modifier = Modifier.weight(1f, fill = false),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = AppIcons.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }

            // Apple iOS 27 Liquid Glass collapsible top navigation bar
            CompositionLocalProvider(
                LocalGlassContentBackdrop provides newsLayerBackdrop,
                LocalAmbientBackdrop provides null
            ) {
                LiquidGlassTopBar(
                    hazeState = topBarHaze,
                    backdrop = newsLayerBackdrop,
                    scrollProgress = if (news.isEmpty()) 1f else collapseFraction,
                    isLoading = uiState.isRefreshing,
                    onHeightMeasured = { measured -> topBarHeight = measured },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(2f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = density.horizontalPadding, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LiquidGlassIconButton(
                            onClick = onBack,
                            icon = AppIcons.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = MaterialTheme.colorScheme.onBackground,
                            hazeState = topBarHaze,
                            modifier = Modifier.testTag("news_close_button")
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LiquidGlassTopTitlePill(
                                title = stringResource(R.string.home_news_btn),
                                collapseFraction = if (news.isEmpty()) 1f else collapseFraction,
                                hazeState = topBarHaze
                            )
                        }

                        LiquidGlassIconButton(
                            onClick = { viewModel.refresh() },
                            icon = AppIcons.Refresh,
                            modifier = Modifier.testTag("news_refresh_button"),
                            contentDescription = stringResource(R.string.common_refresh),
                            isLoading = uiState.isRefreshing,
                            hazeState = topBarHaze
                        )
                    }
                }
            }

            if (navBottomPadding > 0.dp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(navBottomPadding + 24.dp)
                        .zIndex(2f)
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Transparent,
                                    0.45f to MaterialTheme.colorScheme.background.copy(alpha = 0.36f),
                                    1.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
                                )
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun NewsErrorCard(@androidx.annotation.StringRes errorRes: Int) {
    GlassCard {
        Text(
            text = stringResource(errorRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(LocalUiDensity.current.cardPadding)
        )
    }
}
