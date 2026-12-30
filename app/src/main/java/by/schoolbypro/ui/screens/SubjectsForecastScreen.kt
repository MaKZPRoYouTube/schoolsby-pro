package by.schoolbypro.ui.screens

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.sizeIn
import by.schoolbypro.ui.components.AdaptivePair
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import by.schoolbypro.R
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.domain.model.SubjectSummary
import by.schoolbypro.forecast.GradeForecastCalculator
import by.schoolbypro.ui.components.AnimatedGpaValue
import by.schoolbypro.ui.components.AppleLargeTitleHeader
import by.schoolbypro.ui.components.ApplePrimaryCapsuleButton
import by.schoolbypro.ui.components.AppleSegmentedControl
import by.schoolbypro.ui.components.AppleSheetGrabber
import by.schoolbypro.ui.components.AppleStatusPill
import by.schoolbypro.ui.components.AppleTintedCapsuleButton
import by.schoolbypro.ui.components.CaptchaDialog
import by.schoolbypro.ui.components.EmptyStateIllustrationCard
import by.schoolbypro.ui.components.GlassCard
import by.schoolbypro.ui.components.LiquidGlassIconButton
import by.schoolbypro.ui.components.liquidGlassRim
import by.schoolbypro.ui.components.liquidGlassShadow
import by.schoolbypro.ui.components.LiquidGlassTopBar
import by.schoolbypro.ui.components.LiquidGlassTopTitlePill
import by.schoolbypro.ui.components.VerificationNeededBanner
import by.schoolbypro.ui.components.MarkBadge
import by.schoolbypro.ui.components.QuarterProgressChart
import by.schoolbypro.ui.components.rememberBottomBarClearance
import by.schoolbypro.ui.components.rememberHeaderCollapseFraction
import by.schoolbypro.ui.components.rememberLiquidPressProgress
import by.schoolbypro.ui.components.rememberLiquidPressState
import by.schoolbypro.ui.components.rememberTopBarFallbackClearance
import by.schoolbypro.ui.components.resolveRimIntensity
import by.schoolbypro.ui.components.trackLiquidPress
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.MarkStyle
import by.schoolbypro.ui.theme.InterFontFamily
import by.schoolbypro.ui.theme.getGradeColor
import by.schoolbypro.ui.theme.getGradeTextColor
import by.schoolbypro.ui.theme.withTabularNumerals
import by.schoolbypro.ui.viewmodel.AnalyticsViewModel
import by.schoolbypro.ui.viewmodel.SubjectSortMode
import by.schoolbypro.ui.util.formatGradeAverage
import by.schoolbypro.ui.util.parseQuarterNumber
import kotlin.math.roundToInt
import by.schoolbypro.ui.icons.AppIcons
import androidx.compose.runtime.CompositionLocalProvider
import by.schoolbypro.ui.components.LocalGlassChromeHaze
import by.schoolbypro.ui.components.LocalGlassContentBackdrop
import by.schoolbypro.ui.components.LocalTabBarMinimizeState
import by.schoolbypro.ui.components.rememberCombinedScreenBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.hazeSource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectsForecastScreen(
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

    val sortedSummaries = remember(state.summaries, state.sortMode) {
        when (state.sortMode) {
            SubjectSortMode.ALPHABET -> state.summaries.sortedBy { it.subject }
            SubjectSortMode.GPA_ASC -> state.summaries.sortedWith(
                compareBy<SubjectSummary> { it.averageGrade <= 0.0 }.thenBy { it.averageGrade }
            )
            SubjectSortMode.AT_RISK -> state.summaries.sortedWith(
                compareBy<SubjectSummary> { it.isAttested }.thenByDescending { it.marksNeededForAttestation }
            )
        }
    }

    val visibleAtRiskSubjects = remember(state.atRiskSubjects) {
        state.atRiskSubjects.filter { !it.isAttested }
    }

    val bottomClearance = rememberBottomBarClearance()
    val fallbackTopClearance = rememberTopBarFallbackClearance(56.dp)
    var topBarHeight by remember { mutableStateOf(fallbackTopClearance) }
    val listState = rememberLazyListState()
    val topBarHaze = LocalGlassChromeHaze.current
    val tabBarMinimizeConnection = LocalTabBarMinimizeState.current?.connection
    val collapseFraction = rememberHeaderCollapseFraction(listState)
    val isBusy = state.isSyncingWeeks || state.isPrefetchingWeeks

    val defaultQuarters = listOf(
        QuarterTab("1", stringResource(R.string.cal_quarter_label, 1), isCurrent = true),
        QuarterTab("2", stringResource(R.string.cal_quarter_label, 2), isCurrent = false),
        QuarterTab("3", stringResource(R.string.cal_quarter_label, 3), isCurrent = false),
        QuarterTab("4", stringResource(R.string.cal_quarter_label, 4), isCurrent = false)
    )
    val quartersToDisplay = state.quarters.ifEmpty { defaultQuarters }
    val selectedQuarter = quartersToDisplay.firstOrNull {
        it.id == state.selectedQuarterId || (state.selectedQuarterId == null && it.isCurrent)
    } ?: quartersToDisplay.first()
    val quarterLabels = quartersToDisplay.mapIndexed { idx, quarter ->
        quarter.id to localizedQuarterTabLabel(quarter, idx)
    }.toMap()
    val listLayerBackdrop = rememberLayerBackdrop()
    val screenBackdrop = rememberCombinedScreenBackdrop(listLayerBackdrop)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .testTag("subjects_list")
                .layerBackdrop(listLayerBackdrop)
                .then(if (topBarHaze != null) Modifier.hazeSource(topBarHaze) else Modifier)
                .then(if (tabBarMinimizeConnection != null) Modifier.nestedScroll(tabBarMinimizeConnection) else Modifier)
                .widthIn(max = 640.dp)
                .fillMaxSize()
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
                    title = stringResource(R.string.subjects_title),
                    collapseFraction = collapseFraction
                )
            }

            if (state.verificationNeeded) {
                item(key = "verification_banner") {
                    VerificationNeededBanner(onVerify = { viewModel.requestVerification() })
                }
            }

            item(key = "subjects_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppleSegmentedControl(
                        options = quartersToDisplay,
                        selected = selectedQuarter,
                        onSelect = { viewModel.selectQuarter(it.id) },
                        labelProvider = { quarter ->
                            quarterLabels[quarter.id] ?: quarter.label
                        },
                        optionTagProvider = { "subjects_quarter_${it.id}" },
                        compactLabel = { parseQuarterNumber(it.label, quartersToDisplay.indexOf(it))?.toString() ?: it.label }
                    )

                    val alphaLabel = stringResource(R.string.subjects_sort_alpha)
                    val gpaAscLabel = stringResource(R.string.subjects_sort_gpa_asc)
                    val riskLabel = stringResource(R.string.subjects_sort_risk)
                    AppleSegmentedControl(
                        options = SubjectSortMode.entries,
                        selected = state.sortMode,
                        onSelect = { viewModel.setSortMode(it) },
                        labelProvider = { mode ->
                            when (mode) {
                                SubjectSortMode.ALPHABET -> alphaLabel
                                SubjectSortMode.GPA_ASC -> gpaAscLabel
                                SubjectSortMode.AT_RISK -> riskLabel
                            }
                        }
                    )
                }
            }

            // Overall Quarter Average Card + Progress Chart
            item(key = "gpa_hero") {
                GlassCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(density.cardPadding + 2.dp)
                    ) {
                        AdaptivePair(minimumWidth = 292.dp, leading = {
                            Column {
                                Text(
                                    text = stringResource(R.string.home_quarter_gpa),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                AnimatedGpaValue(
                                    value = state.overallAverage,
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.report_subjects_count, sortedSummaries.size),
                                    style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Crossfade(
                                    targetState = isBusy,
                                    animationSpec = tween(if (appearance.reduceMotion) 0 else 180),
                                    label = "subjects_sync_crossfade"
                                ) { syncing ->
                                    if (syncing) {
                                        AppleStatusPill(
                                            text = stringResource(R.string.subjects_syncing_weeks),
                                            isLoading = true
                                        )
                                    } else {
                                        AppleTintedCapsuleButton(
                                            text = stringResource(R.string.subjects_sync_all),
                                            leadingIcon = AppIcons.Refresh,
                                            onClick = { viewModel.syncAllWeeks(silent = false) },
                                            modifier = Modifier.testTag("subjects_sync_all_button")
                                        )
                                    }
                                }
                            }
                        }) {
                            if (state.overallAverage > 0.0) {
                                val rounded = state.overallAverage.roundToInt().coerceIn(1, 10)
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 52.dp, minHeight = 52.dp)
                                        .clip(CircleShape)
                                        .background(getGradeTextColor(rounded, false, false)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$rounded",
                                        modifier = Modifier.padding(6.dp),
                                        color = Color.White,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (density.isCompact) 19.sp else 22.sp
                                    )
                                }
                            }
                        }

                        if (state.gpaTrend.isNotEmpty() || state.overallAverage > 0.0) {
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Crossfade(
                                targetState = state.gpaTrend,
                                animationSpec = if (appearance.reduceMotion) androidx.compose.animation.core.tween(0) else androidx.compose.animation.core.tween(260),
                                label = "subjects_gpa_chart_crossfade"
                            ) { trend ->
                                QuarterProgressChart(
                                    points = trend,
                                    compactHeight = 88.dp
                                )
                            }
                        }
                    }
                }
            }

            // Non-Attestation Radar
            if (visibleAtRiskSubjects.isNotEmpty()) {
                item(key = "at_risk_radar") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = AppIcons.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.home_at_risk_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.home_at_risk_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            visibleAtRiskSubjects.forEach { item ->
                                Text(
                                    text = "• ${item.subject}: ${item.grades.size}/${GradeForecastCalculator.MIN_MARKS_FOR_ATTESTATION}",
                                    style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            if (sortedSummaries.isEmpty()) {
                item(key = "subjects_empty") {
                    EmptyStateIllustrationCard(
                        imageRes = R.drawable.img_empty_analytics_1797074168580,
                        isLoading = isBusy,
                        title = if (isBusy) {
                            stringResource(R.string.subjects_syncing_weeks)
                        } else {
                            stringResource(R.string.empty_subjects_title)
                        },
                        subtitle = stringResource(R.string.empty_subjects_subtitle),
                        actionLabel = if (!isBusy) stringResource(R.string.subjects_sync_all) else null,
                        onAction = if (!isBusy) {
                            { viewModel.syncAllWeeks(silent = false) }
                        } else null
                    )
                }
            } else {
                itemsIndexed(
                    items = sortedSummaries,
                    key = { index, s -> "${index}_${s.subject}" }
                ) { _, summary ->
                    SubjectForecastCard(
                        summary = summary,
                        modifier = if (appearance.reduceMotion) Modifier else Modifier.animateItem(),
                        onSimulateClick = { viewModel.startSimulation(summary) }
                    )
                }
            }
        }

        // Apple iOS 27 Liquid Glass compact collapsible top navigation bar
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
                            title = stringResource(R.string.tab_subjects),
                            collapseFraction = collapseFraction
                        )
                    }

                    LiquidGlassIconButton(
                        onClick = { viewModel.syncAllWeeks(silent = false) },
                        icon = AppIcons.Refresh,
                        contentDescription = stringResource(R.string.subjects_sync_all),
                        isLoading = isBusy,
                        modifier = Modifier.testTag("subjects_top_refresh_button")
                    )
                }
            }
        }
    }

    state.simulationSubject?.let { subject ->
        val sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
        val sheetShape = remember { RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) }
        val rimIntensity = resolveRimIntensity(
            increaseContrast = appearance.increaseContrast,
            reduceMotion = appearance.reduceMotion
        ) * 0.8f
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeSimulation() },
            sheetState = sheetState,
            // The grabber lives in the sheet chrome (dragHandle slot), not in the
            // scrolling content: it stays pinned to the sheet top while the
            // forecast scrolls and travels together with the sheet when it is
            // dragged away or dismissed. Inside the scrollable column it used
            // to scroll off and vanish.
            dragHandle = { AppleSheetGrabber() },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = sheetShape,
            modifier = Modifier.liquidGlassRim(
                shape = sheetShape,
                isDark = appearance.isDark,
                intensity = rimIntensity
            )
        ) {
            SubjectForecastSheet(
                subject = subject,
                disabledIndices = state.disabledOriginalIndices,
                addedGrades = state.addedSimulatedGrades,
                simulatedAverage = state.simulatedAverage,
                simulatedPredictedMark = state.simulatedPredictedMark,
                simulatedIsAttested = state.simulatedIsAttested,
                simulatedMarksNeeded = state.simulatedMarksNeeded,
                onToggleOriginal = { viewModel.toggleOriginalGrade(it) },
                onAddGrade = { viewModel.addSimulatedGrade(it) },
                onRemoveAdded = { viewModel.removeAddedSimulatedGrade(it) },
                onApplyGoal = { viewModel.applyGoalMarks(it) },
                onReset = { viewModel.resetSimulation() },
                onClose = { viewModel.closeSimulation() }
            )
        }
    }
}

@Composable
private fun SubjectForecastCard(
    summary: SubjectSummary,
    modifier: Modifier = Modifier,
    onSimulateClick: () -> Unit
) {
    val density = LocalUiDensity.current
    val displayAverage = summary.averageGrade
    val displayPredicted = summary.predictedGrade
    val displayIsAttested = summary.isAttested
    val displayMarksNeeded = summary.marksNeededForAttestation
    val isBorderline = remember(displayAverage) {
        GradeForecastCalculator.isBorderlineAverage(displayAverage)
    }
    val displayTokens = remember(summary.rawMarks, summary.grades) {
        if (summary.rawMarks.isNotEmpty()) summary.rawMarks else summary.grades.map { it.toString() }
    }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onSimulateClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(density.cardPadding)
        ) {
            AdaptivePair(minimumWidth = 300.dp, leading = {
                Text(
                    text = summary.subject,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }) {
                if (displayPredicted > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            modifier = Modifier.weight(1f, fill = false),
                            text = if (displayIsAttested) {
                                stringResource(R.string.report_forecast_hint)
                            } else {
                                "${stringResource(R.string.report_forecast_hint)} (${stringResource(R.string.mark_not_attested)})"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (displayIsAttested) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                        MarkBadge(
                            markText = "$displayPredicted",
                            isForecast = true,
                            sizeDp = density.smallBadgeSize + 2.dp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (summary.grades.isEmpty() && displayAverage <= 0.0) {
                        stringResource(R.string.mark_not_attested)
                    } else {
                        formatGradeAverage(displayAverage)
                    },
                    style = MaterialTheme.typography.titleSmall.withTabularNumerals(),
                    fontWeight = FontWeight.SemiBold,
                    color = if (summary.grades.isEmpty() && displayAverage <= 0.0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )

                if (displayIsAttested) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.subjects_attested),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                } else {
                    Text(
                        text = pluralStringResource(
                            R.plurals.subjects_need_marks,
                            displayMarksNeeded,
                            displayMarksNeeded
                        ),
                        style = MaterialTheme.typography.labelMedium.withTabularNumerals(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (isBorderline && summary.grades.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.subjects_borderline),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            if (displayTokens.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Tokens repeat ("9", "9", ...), so stable keys need the index —
                    // without keys LazyRow reuses the wrong badge on list changes.
                    itemsIndexed(displayTokens, key = { index, _ -> index }) { _, token ->
                        MarkBadge(markText = token, sizeDp = density.smallBadgeSize + 2.dp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            AppleTintedCapsuleButton(
                text = stringResource(R.string.subjects_open_simulator),
                leadingIcon = AppIcons.Calculate,
                onClick = onSimulateClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("simulate_button_${summary.subject}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectForecastSheet(
    subject: SubjectSummary,
    disabledIndices: Set<Int>,
    addedGrades: List<Int>,
    simulatedAverage: Double,
    simulatedPredictedMark: Int,
    simulatedIsAttested: Boolean,
    simulatedMarksNeeded: Int,
    onToggleOriginal: (Int) -> Unit,
    onAddGrade: (Int) -> Unit,
    onRemoveAdded: (Int) -> Unit,
    onApplyGoal: (Int) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit
) {
    val appearance = LocalAppearance.current
    val density = LocalUiDensity.current
    val style = appearance.markStyle

    val outcomeColor by animateColorAsState(
        targetValue = if (simulatedIsAttested && simulatedPredictedMark > 0) {
            getGradeTextColor(simulatedPredictedMark, isAbsent = false, appearance.isDark)
        } else {
            MaterialTheme.colorScheme.error
        },
        animationSpec = tween(if (appearance.reduceMotion) 0 else 200),
        label = "sim_outcome_color"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (density.isCompact) 16.dp else 20.dp, vertical = 4.dp)
            .then(
                if (appearance.reduceMotion) Modifier
                else Modifier.animateContentSize(
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                )
            )
    ) {
        Text(
            text = stringResource(R.string.sim_title, subject.subject),
            style = MaterialTheme.typography.titleLarge,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Before vs After inset summary block (no double border inside sheet)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f))
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.sim_was),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatGradeAverage(subject.averageGrade),
                        style = MaterialTheme.typography.headlineSmall.withTabularNumerals(),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                    val notAttested = stringResource(R.string.mark_not_attested)
                    val origMark = if (subject.isAttested) "${subject.predictedGrade}" else "${subject.predictedGrade} ($notAttested)"
                    Text(
                        text = stringResource(R.string.sim_outcome, origMark),
                        style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.sim_becomes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    AnimatedGpaValue(
                        value = simulatedAverage,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    val simDelta = simulatedAverage - subject.averageGrade
                    AnimatedVisibility(
                        visible = simulatedAverage > 0.0 && subject.averageGrade > 0.0 &&
                            kotlin.math.abs(simDelta) >= 0.005,
                        enter = fadeIn(tween(if (appearance.reduceMotion) 0 else 160)),
                        exit = fadeOut(tween(if (appearance.reduceMotion) 0 else 120)),
                        label = "sim_delta_line"
                    ) {
                        val sign = if (simDelta > 0) "+" else ""
                        val deltaColor = if (simDelta > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                        Text(
                            text = "$sign${formatGradeAverage(simDelta)}",
                            style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                            fontWeight = FontWeight.SemiBold,
                            color = deltaColor
                        )
                    }
                    val notAttested = stringResource(R.string.mark_not_attested)
                    val simLabel = when {
                        simulatedPredictedMark == 0 -> notAttested
                        simulatedIsAttested -> "$simulatedPredictedMark"
                        else -> "$simulatedPredictedMark ($notAttested: -$simulatedMarksNeeded)"
                    }
                    Text(
                        text = stringResource(R.string.sim_outcome, simLabel),
                        style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                        fontWeight = FontWeight.Bold,
                        color = outcomeColor
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = stringResource(R.string.sim_tap_to_toggle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            subject.grades.forEachIndexed { index, grade ->
                val isDisabled = disabledIndices.contains(index)
                val badgePress = rememberLiquidPressState()
                val badgeProgress = rememberLiquidPressProgress(badgePress, label = "sim_orig_$index")
                val badgeScale = 1f + 0.12f * badgeProgress
                val participation = stringResource(if (isDisabled) R.string.sim_excluded else R.string.sim_included)
                MarkBadge(
                    markText = "$grade",
                    isCrossedOut = isDisabled,
                    sizeDp = 48.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .graphicsLayer {
                            scaleX = badgeScale
                            scaleY = badgeScale
                        }
                        .trackLiquidPress(badgePress, insideScrollable = true)
                        .semantics { stateDescription = participation }
                        .toggleable(value = !isDisabled, role = Role.Checkbox) { onToggleOriginal(index) }
                        .testTag("sim_orig_mark_$index")
                )
            }

            addedGrades.forEachIndexed { addedIdx, grade ->
                val addedPress = rememberLiquidPressState()
                val addedProgress = rememberLiquidPressProgress(addedPress, label = "sim_add_chip_$addedIdx")
                val addedScale = 1f + 0.12f * addedProgress
                MarkBadge(
                    markText = "+$grade",
                    isAddedHighlight = true,
                    sizeDp = 48.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .graphicsLayer {
                            scaleX = addedScale
                            scaleY = addedScale
                        }
                        .trackLiquidPress(addedPress, insideScrollable = true)
                        .clickable(onClickLabel = stringResource(R.string.sim_remove), role = Role.Button) { onRemoveAdded(addedIdx) }
                        .testTag("sim_added_mark_$addedIdx")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Quick target goal capsules
        val nextTarget = (subject.predictedGrade + 1).coerceIn(4, 10)
        val targets = listOf(nextTarget, 10).distinct()
        val actionWidth = 154.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            targets.forEach { target ->
                val advice = GradeForecastCalculator.calculateRequiredMarks(
                    subject.grades.filterIndexed { i, _ -> !disabledIndices.contains(i) } + addedGrades,
                    targetMark = target,
                    gradeToGet = 10
                )
                val labelText = if (advice != null && advice.marksCountNeeded == 0) {
                    "${stringResource(R.string.sim_goal_title, target)} ✓"
                } else if (advice != null) {
                    "${stringResource(R.string.sim_goal_title, target)} (+${advice.marksCountNeeded}×10)"
                } else {
                    stringResource(R.string.sim_goal_title, target)
                }
                AppleTintedCapsuleButton(
                    text = labelText,
                    enabled = advice != null && advice.marksCountNeeded > 0,
                    onClick = { onApplyGoal(target) },
                    modifier = Modifier.weight(1f).widthIn(min = actionWidth)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = stringResource(R.string.sim_add_mark),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))

        val paletteShape = remember(style) {
            when (style) {
                MarkStyle.GLASS_SQUIRCLE -> RoundedCornerShape(12.dp)
                MarkStyle.VIVID_PILL -> RoundedCornerShape(50)
                MarkStyle.MINIMAL_RING -> CircleShape
                MarkStyle.CLASSIC_TILE -> RoundedCornerShape(8.dp)
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = 5,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (mark in 10 downTo 1) {
                SimMarkAddButton(
                    mark = mark,
                    style = style,
                    shape = paletteShape,
                    isDark = appearance.isDark,
                    onClick = { onAddGrade(mark) },
                    modifier = Modifier.weight(1f).widthIn(min = 48.dp).testTag("sim_add_$mark")
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppleTintedCapsuleButton(
                text = stringResource(R.string.common_reset),
                leadingIcon = AppIcons.Refresh,
                onClick = onReset,
                modifier = Modifier
                    .weight(1f).widthIn(min = actionWidth)
                    .testTag("sim_reset_button")
            )

            ApplePrimaryCapsuleButton(
                text = stringResource(R.string.common_done),
                leadingIcon = AppIcons.Close,
                onClick = onClose,
                modifier = Modifier
                    .weight(1f).widthIn(min = actionWidth)
                    .testTag("sim_done_button")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SimMarkAddButton(
    mark: Int,
    style: MarkStyle,
    shape: androidx.compose.ui.graphics.Shape,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalAppearance.current
    val pressState = rememberLiquidPressState()
    val pressProgress = rememberLiquidPressProgress(
        pressState = pressState,
        label = "sim_mark_btn_$mark"
    )
    val pressScale = 1f + 0.10f * pressProgress
    val gradeColor = getGradeColor(mark)
    val ink = if (appearance.increaseContrast) MaterialTheme.colorScheme.onSurface
        else getGradeTextColor(mark, isAbsent = false, isDark)
    val solid = style == MarkStyle.VIVID_PILL || style == MarkStyle.CLASSIC_TILE
    val bgColor = when {
        appearance.increaseContrast -> MaterialTheme.colorScheme.surface
        solid -> ink
        style == MarkStyle.MINIMAL_RING -> MaterialTheme.colorScheme.surface
        else -> gradeColor.copy(alpha = if (isDark) 0.18f else 0.12f)
    }
    val textColor = when {
        !solid || appearance.increaseContrast -> ink
        isDark -> Color.Black
        else -> Color.White
    }
    val borderWidth = when (style) {
        MarkStyle.MINIMAL_RING -> 1.75.dp
        MarkStyle.GLASS_SQUIRCLE -> 1.dp
        else -> 0.dp
    }
    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    ) * (0.45f + 0.90f * pressProgress)

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .liquidGlassShadow(
                shape = shape,
                elevation = if (pressProgress > 0.18f) 10.dp else 2.dp,
                isDark = isDark
            )
            .clip(shape)
            .background(bgColor)
            .then(
                if (borderWidth > 0.dp) {
                    Modifier.border(
                        borderWidth,
                        gradeColor.copy(alpha = if (style == MarkStyle.GLASS_SQUIRCLE) 0.55f else 1f),
                        shape
                    )
                } else Modifier
            )
            .trackLiquidPress(
                state = pressState,
                insideScrollable = true
            )
            .drawBehind {
                if (pressProgress > 0.01f) {
                    val glowCenter = Offset(
                        x = size.width * pressState.touchNorm.x,
                        y = size.height * pressState.touchNorm.y
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (if (isDark) 0.30f else 0.45f) * pressProgress),
                                Color.Transparent
                            ),
                            center = glowCenter,
                            radius = size.maxDimension * 0.72f
                        )
                    )
                }
            }
            .liquidGlassRim(shape = shape, isDark = isDark, intensity = rimIntensity)
            .clickable(onClickLabel = stringResource(R.string.sim_add_mark), onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$mark",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = textColor
        )
    }
}
