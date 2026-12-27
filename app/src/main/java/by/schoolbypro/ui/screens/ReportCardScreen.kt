package by.schoolbypro.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import by.schoolbypro.R
import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.domain.BelarusSchoolCalendar
import by.schoolbypro.domain.model.SubjectSummary
import by.schoolbypro.forecast.GradeForecastCalculator
import by.schoolbypro.ui.components.AnimatedGpaValue
import java.util.Locale
import by.schoolbypro.ui.components.AppleLargeTitleHeader
import by.schoolbypro.ui.components.AppleStatusPill
import by.schoolbypro.ui.components.CaptchaDialog
import by.schoolbypro.ui.components.EmptyStateIllustrationCard
import by.schoolbypro.ui.components.GlassCard
import by.schoolbypro.ui.components.LiquidGlassIconButton
import by.schoolbypro.ui.components.LiquidGlassTopBar
import by.schoolbypro.ui.components.LiquidGlassTopTitlePill
import by.schoolbypro.ui.components.VerificationNeededBanner
import by.schoolbypro.ui.components.MarkBadge
import by.schoolbypro.ui.components.rememberBottomBarClearance
import by.schoolbypro.ui.components.rememberHeaderCollapseFraction
import by.schoolbypro.ui.components.rememberTopBarFallbackClearance
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.InterFontFamily
import by.schoolbypro.ui.theme.withTabularNumerals
import by.schoolbypro.ui.viewmodel.AnalyticsViewModel
import by.schoolbypro.ui.icons.AppIcons
import androidx.compose.runtime.CompositionLocalProvider
import by.schoolbypro.ui.components.LocalGlassChromeHaze
import by.schoolbypro.ui.components.LocalGlassContentBackdrop
import by.schoolbypro.ui.components.LocalTabBarMinimizeState
import by.schoolbypro.ui.components.rememberCombinedScreenBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.hazeSource

internal data class MergedReportRow(
    val subject: String,
    val q1: String?,
    val q1Forecast: Boolean,
    val q2: String?,
    val q2Forecast: Boolean,
    val q3: String?,
    val q3Forecast: Boolean,
    val q4: String?,
    val q4Forecast: Boolean,
    val year: String?,
    val yearForecast: Boolean,
    val exam: String?,
    val finalMark: String?
)

@Composable
fun ReportCardScreen(
    viewModel: AnalyticsViewModel,
    sessionStorage: SessionStorage,
    onSyncCookies: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val appearance = LocalAppearance.current
    val density = LocalUiDensity.current

    state.captchaUrl?.takeIf { state.showCaptchaDialog }?.let { captchaUrl ->
        CaptchaDialog(
            captchaUrl = captchaUrl,
            sessionStorage = sessionStorage,
            onSyncCookies = onSyncCookies,
            onSolved = { viewModel.onCaptchaSolved(it) },
            onDismiss = { viewModel.dismissCaptcha() }
        )
    }

    val mergedRows = remember(
        state.termMarks,
        state.currentQuarterSummaries,
        state.currentQuarterIndex
    ) {
        buildMergedReportRows(
            termMarks = state.termMarks,
            currentSummaries = state.currentQuarterSummaries,
            currentQuarterIndex = state.currentQuarterIndex
        )
    }

    val overallYearGpa = remember(mergedRows, state.overallAverage) {
        val values = mergedRows.mapNotNull { row ->
            val target = row.finalMark ?: row.year
            target?.replace("~", "")?.let { GradeForecastCalculator.parseMarkString(it) }?.firstOrNull()
        }
        if (values.isNotEmpty()) values.average() else state.overallAverage
    }

    val bottomClearance = rememberBottomBarClearance()
    val fallbackTopClearance = rememberTopBarFallbackClearance(56.dp)
    var topBarHeight by remember { mutableStateOf(fallbackTopClearance) }
    val listState = rememberLazyListState()
    val topBarHaze = LocalGlassChromeHaze.current
    val tabBarMinimizeConnection = LocalTabBarMinimizeState.current?.connection
    val collapseFraction = rememberHeaderCollapseFraction(listState)
    val isBusy = state.isSyncingTermMarks || state.isPrefetchingWeeks
    val listLayerBackdrop = rememberLayerBackdrop()
    val screenBackdrop = rememberCombinedScreenBackdrop(listLayerBackdrop)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .layerBackdrop(listLayerBackdrop)
                .then(if (topBarHaze != null) Modifier.hazeSource(topBarHaze) else Modifier)
                .then(if (tabBarMinimizeConnection != null) Modifier.nestedScroll(tabBarMinimizeConnection) else Modifier)
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(
                start = density.horizontalPadding,
                end = density.horizontalPadding,
                top = topBarHeight + 2.dp,
                bottom = bottomClearance
            ),
            verticalArrangement = Arrangement.spacedBy(density.sectionSpacing)
        ) {
            item(key = "large_title") {
                AppleLargeTitleHeader(
                    title = stringResource(R.string.report_title),
                    subtitle = stringResource(R.string.report_subtitle),
                    collapseFraction = collapseFraction
                )
            }

            if (state.verificationNeeded) {
                item(key = "verification_banner") {
                    VerificationNeededBanner(onVerify = { viewModel.requestVerification() })
                }
            }

            item(key = "report_summary_hero") {
                GlassCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(density.cardPadding + 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.report_avg),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            AnimatedGpaValue(
                                value = overallYearGpa,
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.report_subjects_count, mergedRows.size),
                                style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AnimatedVisibility(
                                visible = isBusy,
                                enter = if (appearance.reduceMotion) androidx.compose.animation.EnterTransition.None
                                    else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150)),
                                exit = if (appearance.reduceMotion) androidx.compose.animation.ExitTransition.None
                                    else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150))
                            ) {
                                Column {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    AppleStatusPill(
                                        text = if (state.isSyncingTermMarks) {
                                            stringResource(R.string.report_loading)
                                        } else {
                                            stringResource(R.string.home_prefetching_weeks)
                                        },
                                        isLoading = true
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            MarkBadge(
                                markText = "9",
                                isForecast = true,
                                sizeDp = 26.dp
                            )
                            Text(
                                text = stringResource(R.string.report_forecast_legend),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (mergedRows.isEmpty()) {
                item(key = "report_empty") {
                    EmptyStateIllustrationCard(
                        imageRes = R.drawable.img_empty_analytics_1797074168580,
                        isLoading = isBusy,
                        title = if (state.isSyncingTermMarks) {
                            stringResource(R.string.report_loading)
                        } else {
                            stringResource(R.string.report_empty)
                        },
                        subtitle = stringResource(R.string.empty_report_subtitle),
                        actionLabel = if (!isBusy) stringResource(R.string.common_refresh) else null,
                        onAction = if (!isBusy) {
                            { viewModel.syncTermMarks(silent = false) }
                        } else null
                    )
                }
            } else {
                itemsIndexed(mergedRows, key = { index, row -> "${index}_${row.subject}" }) { _, row ->
                    GlassCard(
                        modifier = if (appearance.reduceMotion) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .animateItem()
                        }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(density.cardPadding)
                        ) {
                            Text(
                                text = row.subject,
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ReportCellChip(
                                    label = stringResource(R.string.report_q1),
                                    mark = row.q1,
                                    isForecast = row.q1Forecast
                                )
                                ReportCellChip(
                                    label = stringResource(R.string.report_q2),
                                    mark = row.q2,
                                    isForecast = row.q2Forecast
                                )
                                ReportCellChip(
                                    label = stringResource(R.string.report_q3),
                                    mark = row.q3,
                                    isForecast = row.q3Forecast
                                )
                                ReportCellChip(
                                    label = stringResource(R.string.report_q4),
                                    mark = row.q4,
                                    isForecast = row.q4Forecast
                                )
                                ReportCellChip(
                                    label = if (row.yearForecast) {
                                        stringResource(R.string.report_year_forecast)
                                    } else {
                                        stringResource(R.string.report_year)
                                    },
                                    mark = row.year,
                                    isForecast = row.yearForecast
                                )
                                if (row.exam != null) {
                                    ReportCellChip(
                                        label = stringResource(R.string.report_exam),
                                        mark = row.exam,
                                        isForecast = false
                                    )
                                }
                                if (row.finalMark != null) {
                                    ReportCellChip(
                                        label = stringResource(R.string.report_final),
                                        mark = row.finalMark,
                                        isForecast = false
                                    )
                                }
                            }

                            if (state.gradeLevel == 10 && BelarusSchoolCalendar.is10thGradeDpySubject(row.subject)) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Info,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.report_dpy_camp_note),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Apple iOS 27 Liquid Glass collapsible top navigation bar
        CompositionLocalProvider(LocalGlassContentBackdrop provides screenBackdrop) {
            LiquidGlassTopBar(
                hazeState = topBarHaze,
                backdrop = screenBackdrop,
                scrollProgress = collapseFraction,
                isLoading = isBusy,
                onHeightMeasured = { measured -> topBarHeight = measured },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(2f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = density.horizontalPadding, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        LiquidGlassTopTitlePill(
                            title = stringResource(R.string.report_title),
                            collapseFraction = collapseFraction
                        )
                    }

                    LiquidGlassIconButton(
                        onClick = { viewModel.syncTermMarks(silent = false) },
                        icon = AppIcons.Refresh,
                        contentDescription = stringResource(R.string.common_refresh),
                        isLoading = state.isSyncingTermMarks,
                        modifier = Modifier.testTag("report_refresh_button")
                    )
                }
            }
        }
    }
}

internal fun buildMergedReportRows(
    termMarks: List<TermMarkItem>,
    currentSummaries: List<SubjectSummary>,
    currentQuarterIndex: Int
): List<MergedReportRow> {
    val summaryBySubject = currentSummaries.associateBy { it.subject.trim().lowercase(Locale.ROOT) }
    val existingSubjects = termMarks.map { it.subject.trim().lowercase(Locale.ROOT) }.toSet()

    val baseItems = termMarks + currentSummaries
        .filter { !existingSubjects.contains(it.subject.trim().lowercase(Locale.ROOT)) }
        .map { TermMarkItem(subject = it.subject) }

    val qIdx = currentQuarterIndex.coerceIn(0, 3)

    return baseItems.map { item ->
        val summary = summaryBySubject[item.subject.trim().lowercase(Locale.ROOT)]
        val liveForecast = summary?.takeIf { it.predictedGrade > 0 }?.predictedGrade?.toString()

        val q1Forecast = item.quarter1.isNullOrBlank() && qIdx == 0 && liveForecast != null
        val q2Forecast = item.quarter2.isNullOrBlank() && qIdx == 1 && liveForecast != null
        val q3Forecast = item.quarter3.isNullOrBlank() && qIdx == 2 && liveForecast != null
        val q4Forecast = item.quarter4.isNullOrBlank() && qIdx == 3 && liveForecast != null

        val q1 = item.quarter1?.takeIf { it.isNotBlank() } ?: if (q1Forecast) liveForecast else null
        val q2 = item.quarter2?.takeIf { it.isNotBlank() } ?: if (q2Forecast) liveForecast else null
        val q3 = item.quarter3?.takeIf { it.isNotBlank() } ?: if (q3Forecast) liveForecast else null
        val q4 = item.quarter4?.takeIf { it.isNotBlank() } ?: if (q4Forecast) liveForecast else null

        val numericQuarterValues = listOfNotNull(q1, q2, q3, q4).flatMap { raw ->
            GradeForecastCalculator.parseMarkString(raw.removePrefix("~"))
        }

        val yearForecastValue = if (item.yearMark.isNullOrBlank() && numericQuarterValues.isNotEmpty()) {
            GradeForecastCalculator.predictAnnual(numericQuarterValues)?.predictedYearMark?.toString()
        } else {
            null
        }

        MergedReportRow(
            subject = item.subject,
            q1 = q1,
            q1Forecast = q1Forecast,
            q2 = q2,
            q2Forecast = q2Forecast,
            q3 = q3,
            q3Forecast = q3Forecast,
            q4 = q4,
            q4Forecast = q4Forecast,
            year = item.yearMark?.takeIf { it.isNotBlank() } ?: yearForecastValue,
            yearForecast = item.yearMark.isNullOrBlank() && yearForecastValue != null,
            exam = item.examMark,
            finalMark = item.finalMark
        )
    }
}

@Composable
private fun ReportCellChip(
    label: String,
    mark: String?,
    isForecast: Boolean
) {
    val density = LocalUiDensity.current
    val chipBadgeSize = density.smallBadgeSize
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isForecast) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                }
            )
            .padding(horizontal = if (density.isCompact) 6.dp else 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (isForecast) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isForecast) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        Spacer(modifier = Modifier.height(4.dp))
        if (!mark.isNullOrBlank()) {
            MarkBadge(
                markText = mark,
                isForecast = isForecast,
                sizeDp = chipBadgeSize
            )
        } else {
            Box(
                modifier = Modifier.size(chipBadgeSize),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "—",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
        }
    }
}
