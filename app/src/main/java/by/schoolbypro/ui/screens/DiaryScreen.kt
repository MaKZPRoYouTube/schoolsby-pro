package by.schoolbypro.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import by.schoolbypro.R
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.domain.model.DayWithLessons
import by.schoolbypro.ui.components.AmbientBackdrop
import by.schoolbypro.ui.components.AppleChecklistButton
import by.schoolbypro.ui.components.AppleGroupedDivider
import by.schoolbypro.ui.components.AppleLargeTitleHeader
import by.schoolbypro.ui.components.AppleSegmentedControl
import by.schoolbypro.ui.components.CaptchaDialog
import by.schoolbypro.ui.components.EmptyStateIllustrationCard
import by.schoolbypro.ui.components.GlassCard
import by.schoolbypro.ui.components.LiquidGlassFloatingPill
import by.schoolbypro.ui.components.LiquidGlassFloatingTopBar
import by.schoolbypro.ui.components.LiquidGlassIconButton
import by.schoolbypro.ui.components.LocalBackdropHazeState
import by.schoolbypro.ui.components.LocalScreenHazeState
import by.schoolbypro.ui.components.MarkBadge
import by.schoolbypro.ui.components.appleBackdropBlur
import by.schoolbypro.ui.components.liquidGlassRefraction
import by.schoolbypro.ui.components.liquidGlassSurface
import by.schoolbypro.ui.components.openExternalUrl
import by.schoolbypro.ui.components.rememberBottomBarClearance
import by.schoolbypro.ui.components.rememberHeaderCollapseFraction
import by.schoolbypro.ui.components.rememberLiquidGlassShader
import by.schoolbypro.ui.components.rememberTopBarFallbackClearance
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.PlusJakartaFontFamily
import by.schoolbypro.ui.theme.StatusPositive
import by.schoolbypro.ui.theme.concentricRadius
import by.schoolbypro.ui.theme.withTabularNumerals
import by.schoolbypro.ui.viewmodel.DiaryViewModel
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val QUARTER_LABEL_REGEX = Regex("^(\\d+)\\s*(четверть|чвэрць|quarter)$", RegexOption.IGNORE_CASE)

@Composable
internal fun localizedQuarterTabLabel(quarter: QuarterTab, index: Int): String {
    val num = QUARTER_LABEL_REGEX.find(quarter.label.trim())
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?: (index + 1).takeIf { quarter.label.isBlank() }
    return if (num != null) stringResource(R.string.cal_quarter_label, num) else quarter.label
}

@Composable
fun DiaryScreen(
    viewModel: DiaryViewModel,
    sessionStorage: SessionStorage,
    onSyncCookies: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val appearance = LocalAppearance.current
    val density = LocalUiDensity.current

    if (state.showCaptchaDialog && state.captchaUrl != null) {
        CaptchaDialog(
            captchaUrl = state.captchaUrl!!,
            sessionStorage = sessionStorage,
            onSyncCookies = onSyncCookies,
            onSolved = { viewModel.onCaptchaSolved(it) },
            onDismiss = { viewModel.dismissCaptcha() }
        )
    }

    val weekRangeLabel = remember(state.days, state.currentWeekDate) {
        val formatter = DateTimeFormatter.ofPattern("dd.MM")
        val firstDate = state.days.firstOrNull()?.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val lastDate = state.days.lastOrNull()?.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        when {
            firstDate != null && lastDate != null && firstDate != lastDate ->
                "${firstDate.format(formatter)} – ${lastDate.format(formatter)}"
            state.currentWeekDate != null -> {
                val start = state.currentWeekDate!!
                "${start.format(formatter)} – ${start.plusDays(5).format(formatter)}"
            }
            else -> null
        }
    }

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

    val bottomClearance = rememberBottomBarClearance()
    val fallbackTopClearance = rememberTopBarFallbackClearance(56.dp)
    var topBarHeight by remember { mutableStateOf(fallbackTopClearance) }
    val listState = rememberLazyListState()
    val collapseFraction = rememberHeaderCollapseFraction(listState)
    val weekGlassShader = rememberLiquidGlassShader()
    val screenHazeState = remember { HazeState() }
    val backdropHazeState = remember { HazeState() }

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
                        bottom = bottomClearance
                    ),
                    verticalArrangement = Arrangement.spacedBy(density.sectionSpacing)
                ) {
                    item(key = "large_title") {
                        AppleLargeTitleHeader(
                            title = stringResource(R.string.diary_title),
                            subtitle = weekRangeLabel,
                            collapseFraction = collapseFraction
                        )
                    }

                    item(key = "quarter_controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppleSegmentedControl(
                                options = quartersToDisplay,
                                selected = selectedQuarter,
                                onSelect = { viewModel.selectQuarter(it.id) },
                                labelProvider = { quarter ->
                                    quarterLabels[quarter.id] ?: quarter.label
                                },
                                optionTagProvider = { "diary_quarter_${it.id}" }
                            )

                            // Sleek Apple iOS 27 Liquid Glass Week Switcher Capsule
                            val switcherOuterRadius = 24.dp
                            val switcherInset = 4.dp
                            val switcherInnerRadius = remember { concentricRadius(switcherOuterRadius, switcherInset) }
                            val switcherShape = remember { RoundedCornerShape(switcherOuterRadius) }
                            val hasSwitcherBlur = !appearance.powerSavingMode && HazeDefaults.blurEnabled()
                            val switcherGlassFill = if (appearance.powerSavingMode) {
                                MaterialTheme.colorScheme.surface
                            } else if (hasSwitcherBlur) {
                                if (appearance.isDark) Color(0xFF1A1B22).copy(alpha = 0.26f) else Color.White.copy(alpha = 0.20f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = if (appearance.isDark) 0.78f else 0.78f)
                            }
                            val switcherFallbackTint = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (!appearance.powerSavingMode) {
                                            Modifier.shadow(
                                                elevation = if (appearance.isDark) 8.dp else 9.dp,
                                                shape = switcherShape,
                                                clip = false,
                                                ambientColor = Color.Black.copy(alpha = if (appearance.isDark) 0.30f else 0.11f),
                                                spotColor = Color.Black.copy(alpha = if (appearance.isDark) 0.26f else 0.08f)
                                            )
                                        } else Modifier
                                    )
                                    .clip(switcherShape)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clip(switcherShape)
                                        .appleBackdropBlur(
                                            hazeState = backdropHazeState,
                                            backgroundColor = MaterialTheme.colorScheme.background,
                                            tintColor = switcherGlassFill,
                                            fallbackTintColor = switcherFallbackTint,
                                            accentTintColor = MaterialTheme.colorScheme.primary.copy(alpha = if (appearance.isDark) 0.05f else 0.03f),
                                            blurRadius = 18.dp,
                                            noiseFactor = 0.03f,
                                            blurEnabled = !appearance.powerSavingMode
                                        )
                                        .liquidGlassRefraction(
                                            cornerRadius = switcherOuterRadius,
                                            enabled = hasSwitcherBlur && !appearance.powerSavingMode,
                                            refractionStrength = 7.dp,
                                            chromaticSpread = 1.4.dp
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .liquidGlassSurface(
                                            cornerRadius = switcherOuterRadius,
                                            glassFill = switcherGlassFill,
                                            tintColor = MaterialTheme.colorScheme.primary,
                                            isDark = appearance.isDark,
                                            powerSavingMode = appearance.powerSavingMode,
                                            shader = weekGlassShader,
                                            hasBackdropBlur = hasSwitcherBlur,
                                            outlineColor = MaterialTheme.colorScheme.outlineVariant
                                        )
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = switcherInset, vertical = switcherInset),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                            val canPrev = state.canPrevWeek && !state.isSyncing
                            val canNext = state.canNextWeek && !state.isSyncing
                            val showBackToCurrent = !state.isOnCurrentQuarterAndWeek

                            Row(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(switcherInnerRadius))
                                    .clickable(enabled = canPrev) { viewModel.loadPrevWeek() }
                                    .alpha(if (canPrev) 1f else 0.35f)
                                    .padding(horizontal = if (density.isCompact) 8.dp else 12.dp, vertical = 6.dp)
                                    .testTag("diary_prev_week_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.diary_prev_week),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = stringResource(R.string.diary_prev_week),
                                    fontSize = if (density.isCompact) 11.sp else 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .padding(horizontal = 4.dp)
                                    .clip(RoundedCornerShape(switcherInnerRadius))
                                    .background(
                                        if (showBackToCurrent) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f)
                                        }
                                    )
                                    .clickable(enabled = showBackToCurrent && !state.isSyncing) {
                                        viewModel.loadCurrentWeek()
                                    }
                                    .padding(horizontal = if (density.isCompact) 6.dp else 10.dp, vertical = 6.dp)
                                    .testTag("diary_current_week_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (showBackToCurrent) {
                                        Icon(
                                            imageVector = Icons.Default.Today,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = if (showBackToCurrent) {
                                            stringResource(R.string.diary_back_to_current)
                                        } else {
                                            weekRangeLabel ?: stringResource(R.string.diary_current_week)
                                        },
                                        style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (showBackToCurrent) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(switcherInnerRadius))
                                    .clickable(enabled = canNext) { viewModel.loadNextWeek() }
                                    .alpha(if (canNext) 1f else 0.35f)
                                    .padding(horizontal = if (density.isCompact) 8.dp else 12.dp, vertical = 6.dp)
                                    .testTag("diary_next_week_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.diary_next_week),
                                    fontSize = if (density.isCompact) 11.sp else 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.diary_next_week),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (state.syncError != null) {
                item(key = "sync_error") {
                    GlassCard(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.90f),
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                    ) {
                        Text(
                            text = state.syncError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            item(key = "week_content") {
                AnimatedContent(
                    targetState = Triple(state.selectedQuarterId, state.currentWeekKey, state.days.isEmpty()),
                    transitionSpec = {
                        if (appearance.powerSavingMode) {
                            ContentTransform(EnterTransition.None, ExitTransition.None)
                        } else {
                            val dir = state.weekTransitionDirection
                            if (dir != 0) {
                                (fadeIn(tween(170)) + slideInHorizontally(
                                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f)
                                ) { width -> dir * (width / 10) }) togetherWith
                                    (fadeOut(tween(120)) + slideOutHorizontally(tween(150)) { width -> -dir * (width / 12) })
                            } else {
                                fadeIn(tween(160)) togetherWith fadeOut(tween(110))
                            }
                        }
                    },
                    label = "diary_content_state"
                ) { (_, _, isEmpty) ->
                    if (isEmpty) {
                        EmptyStateIllustrationCard(
                            imageRes = R.drawable.img_empty_diary_1797074167164,
                            isLoading = state.isSyncing,
                            title = if (state.isSyncing) {
                                stringResource(R.string.diary_loading)
                            } else {
                                stringResource(R.string.diary_no_lessons)
                            },
                            subtitle = stringResource(R.string.empty_diary_subtitle),
                            actionLabel = if (!state.isSyncing) stringResource(R.string.common_refresh) else null,
                            onAction = if (!state.isSyncing) {
                                { viewModel.sync(force = true) }
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(density.sectionSpacing)
                        ) {
                            if (state.hasWeekMetadata) {
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (state.isSigned) Icons.Default.CheckCircle else Icons.Default.Schedule,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = if (state.isSigned) StatusPositive else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (state.isSigned) {
                                                    stringResource(R.string.diary_signed)
                                                } else {
                                                    stringResource(R.string.diary_not_signed)
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (state.isSigned) StatusPositive else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (state.missedLessons != null) {
                                            Text(
                                                text = stringResource(
                                                    R.string.diary_absences,
                                                    state.missedLessons ?: 0,
                                                    state.missedUnexcused ?: 0
                                                ),
                                                style = MaterialTheme.typography.labelMedium.withTabularNumerals(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.upcomingTests.isNotEmpty()) {
                                GlassCard(
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = stringResource(R.string.diary_upcoming_tests),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Text(
                                                text = state.upcomingTests.take(4).joinToString(", ") { it.subject },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            }

                            state.days.forEachIndexed { dayIndex, day ->
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    DaySectionHeader(
                                        day = day,
                                        modifier = Modifier.padding(
                                            top = if (dayIndex == 0) 0.dp else 4.dp,
                                            bottom = 6.dp
                                        )
                                    )
                                    if (day.lessons.isEmpty()) {
                                        GlassCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = stringResource(R.string.diary_no_lessons),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(16.dp)
                                            )
                                        }
                                    } else {
                                        GlassCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                                day.lessons.forEachIndexed { lessonIdx, lesson ->
                                                    val hwKey = "${day.dayId}_${lesson.number}_${lesson.subject}"
                                                    DiaryLessonRow(
                                                        lesson = lesson,
                                                        isCompleted = state.completedHomeworkKeys.contains(hwKey),
                                                        onToggleHomework = { viewModel.toggleHomeworkCompleted(hwKey) },
                                                        checkboxTag = "diary_day_${dayIndex}_hw_checkbox_${lessonIdx}"
                                                    )
                                                    if (lessonIdx < day.lessons.lastIndex) {
                                                        AppleGroupedDivider(
                                                            insetStart = if (density.isCompact) 50.dp else 58.dp,
                                                            insetEnd = density.rowHorizontalPadding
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
            }
        }
    }
            }

            // Apple iOS 27 Floating Liquid Glass Top Toolbar
            LiquidGlassFloatingTopBar(
                scrollProgress = collapseFraction,
                isLoading = state.isSyncing,
                onHeightMeasured = { measured -> topBarHeight = measured },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(2f),
                leadingContent = {
                    LiquidGlassFloatingPill(cornerRadius = 24.dp) {
                        Column(
                            modifier = Modifier.padding(
                                horizontal = 14.dp,
                                vertical = if (weekRangeLabel != null) 7.dp else 10.dp
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.diary_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (weekRangeLabel != null) {
                                Text(
                                    text = weekRangeLabel,
                                    style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                },
                trailingContent = {
                    LiquidGlassIconButton(
                        onClick = { viewModel.sync(force = true) },
                        icon = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.common_refresh),
                        isLoading = state.isSyncing,
                        modifier = Modifier.testTag("diary_refresh_button")
                    )
                }
            )
        }
    }
}

@Composable
private fun DaySectionHeader(
    day: DayWithLessons,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = day.label ?: day.dateIso ?: stringResource(R.string.diary_title),
            style = MaterialTheme.typography.titleMedium,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        if (day.lessons.isNotEmpty()) {
            Text(
                text = "${day.lessons.size}",
                style = MaterialTheme.typography.labelMedium.withTabularNumerals(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiaryLessonRow(
    lesson: Lesson,
    isCompleted: Boolean,
    onToggleHomework: () -> Unit,
    checkboxTag: String
) {
    val context = LocalContext.current
    val density = LocalUiDensity.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = density.rowHorizontalPadding, vertical = density.rowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(if (density.isCompact) 28.dp else 32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${lesson.number ?: "•"}",
                style = MaterialTheme.typography.labelMedium.withTabularNumerals(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.width(if (density.isCompact) 10.dp else 12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = lesson.subject,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (!lesson.homework.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = lesson.homework ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (isCompleted) 0.5f else 0.9f
                        ),
                        textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    )
                }
            }

            if (lesson.hasAttachment || lesson.homeworkLinks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (lesson.homeworkLinks.isNotEmpty()) {
                        lesson.homeworkLinks.forEachIndexed { idx, link ->
                            val isAttachment = link.contains("attachment", ignoreCase = true) ||
                                link.contains("download", ignoreCase = true)
                            val label = if (isAttachment) {
                                stringResource(R.string.diary_attachment) + if (lesson.homeworkLinks.size > 1) " #${idx + 1}" else ""
                            } else {
                                stringResource(R.string.diary_link) + if (lesson.homeworkLinks.size > 1) " #${idx + 1}" else ""
                            }
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { openExternalUrl(context, link) },
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    } else if (lesson.hasAttachment) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.diary_attachment),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (lesson.looksLikeUpcomingTest) {
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.diary_test_badge),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (!lesson.homework.isNullOrBlank()) {
            AppleChecklistButton(
                checked = isCompleted,
                onToggle = onToggleHomework,
                contentDescription = lesson.subject,
                modifier = Modifier.testTag(checkboxTag)
            )
        }

        val markDisplay = lesson.mark ?: lesson.grade?.toString()
        if (!markDisplay.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(4.dp))
            MarkBadge(markText = markDisplay, sizeDp = density.badgeSize)
        } else if (lesson.isAbsent) {
            Spacer(modifier = Modifier.width(4.dp))
            MarkBadge(markText = stringResource(R.string.mark_absent_short), sizeDp = density.badgeSize)
        }
    }
}
