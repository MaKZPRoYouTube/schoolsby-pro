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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import by.schoolbypro.R
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.ui.components.AmbientBackdrop
import by.schoolbypro.ui.components.AppleLargeTitleHeader
import by.schoolbypro.ui.components.CaptchaDialog
import by.schoolbypro.ui.components.EmptyStateIllustrationCard
import by.schoolbypro.ui.components.GlassCard
import by.schoolbypro.ui.components.LiquidGlassFloatingPill
import by.schoolbypro.ui.components.LiquidGlassFloatingTopBar
import by.schoolbypro.ui.components.LiquidGlassIconButton
import by.schoolbypro.ui.components.LocalBackdropHazeState
import by.schoolbypro.ui.components.LocalScreenHazeState
import by.schoolbypro.ui.components.openExternalUrl
import by.schoolbypro.ui.components.rememberHeaderCollapseFraction
import by.schoolbypro.ui.components.rememberTopBarFallbackClearance
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.PlusJakartaFontFamily
import by.schoolbypro.ui.theme.withTabularNumerals
import by.schoolbypro.ui.viewmodel.NewsViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

@Composable
fun NewsScreen(
    viewModel: NewsViewModel,
    sessionStorage: SessionStorage,
    onSyncCookies: (String) -> Unit,
    onBack: () -> Unit
) {
    val news by viewModel.news.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (uiState.showCaptchaDialog && uiState.captchaUrl != null) {
        CaptchaDialog(
            captchaUrl = uiState.captchaUrl!!,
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
    val collapseFraction = rememberHeaderCollapseFraction(listState)
    val screenHazeState = remember { HazeState() }
    val backdropHazeState = remember { HazeState() }

    LaunchedEffect(Unit) {
        if (news.isEmpty()) viewModel.refresh()
    }

    CompositionLocalProvider(
        LocalScreenHazeState provides screenHazeState,
        LocalBackdropHazeState provides backdropHazeState
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .haze(state = screenHazeState)
            ) {
                AmbientBackdrop(
                    modifier = Modifier
                        .fillMaxSize()
                        .haze(state = backdropHazeState)
                )
                if (news.isEmpty()) {
                    Box(
                        modifier = Modifier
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
                        EmptyStateIllustrationCard(
                            imageRes = R.drawable.img_empty_news_1797074169106,
                            isLoading = uiState.isRefreshing,
                            title = if (uiState.isRefreshing) {
                                stringResource(R.string.news_loading)
                            } else {
                                stringResource(R.string.empty_news_title)
                            },
                            subtitle = stringResource(R.string.empty_news_subtitle),
                            actionLabel = if (!uiState.isRefreshing) stringResource(R.string.common_refresh) else null,
                            onAction = if (!uiState.isRefreshing) {
                                { viewModel.refresh() }
                            } else null
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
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

                    itemsIndexed(news, key = { index, it -> "${index}_${it.id}" }) { _, item ->
                        GlassCard(
                            modifier = if (appearance.powerSavingMode) Modifier else Modifier.animateItem()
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
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = PlusJakartaFontFamily,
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
                                if (!item.url.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable { openExternalUrl(context, item.url) },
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
                                                text = "schools.by",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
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

            // Apple iOS 27 Floating Liquid Glass Top Toolbar
            val titleAlpha = if (news.isEmpty()) 1f else ((collapseFraction - 0.12f) / 0.68f).coerceIn(0f, 1f)
            LiquidGlassFloatingTopBar(
                scrollProgress = if (news.isEmpty()) 1f else collapseFraction,
                isLoading = uiState.isRefreshing,
                alwaysShowLeading = true,
                onHeightMeasured = { measured -> topBarHeight = measured },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(2f),
                leadingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassIconButton(
                            onClick = onBack,
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_close),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("news_back_button")
                        )
                        if (titleAlpha > 0.02f) {
                            LiquidGlassFloatingPill(
                                cornerRadius = 24.dp,
                                modifier = Modifier.graphicsLayer { alpha = titleAlpha }
                            ) {
                                Text(
                                    text = stringResource(R.string.home_news_btn),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                },
                trailingContent = {
                    LiquidGlassIconButton(
                        onClick = { viewModel.refresh() },
                        icon = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.common_refresh),
                        isLoading = uiState.isRefreshing
                    )
                }
            )
        }
    }
}
