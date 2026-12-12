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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import by.schoolbypro.R
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.domain.model.DayWithLessons
import by.schoolbypro.ui.components.CaptchaDialog
import by.schoolbypro.ui.components.EmptyStateIllustrationCard
import by.schoolbypro.ui.components.GlassCard
import by.schoolbypro.ui.components.LiquidGlassTopBar
import by.schoolbypro.ui.components.MarkBadge
import by.schoolbypro.ui.components.TelegramPillChip
import by.schoolbypro.ui.components.liquidGlassSurface
import by.schoolbypro.ui.components.openExternalUrl
import by.schoolbypro.ui.components.rememberBottomBarClearance
import by.schoolbypro.ui.components.rememberLiquidGlassShader
import by.schoolbypro.ui.components.rememberTopBarFallbackClearance
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.PlusJakartaFontFamily
import by.schoolbypro.ui.theme.StatusPositive
import by.schoolbypro.ui.theme.concentricRadius
import by.schoolbypro.ui.viewmodel.DiaryViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun DiaryScreen(
    viewModel: DiaryViewModel
) {
    val state by viewModel.uiState.collectAsState()
    val appearance = LocalAppearance.current
    val density = LocalUiDensity.current

    if (state.showCaptchaDialog && state.captchaUrl != null) {
        CaptchaDialog(
            captchaUrl = state.captchaUrl!!,
            onSolved = { viewModel.onCaptchaSolved() },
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

    val bottomClearance = rememberBottomBarClearance()
    val fallbackTopClearance = rememberTopBarFallbackClearance(154.dp)
    var topBarHeight by remember { mutableStateOf(fallbackTopClearance) }
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 6
        }
    }

    val weekGlassShader = rememberLiquidGlassShader()

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed edge-to-edge Diary Feed scrolling smoothly beneath header & bottom bar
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = density.horizontalPadding,
                            end = density.horizontalPadding,
                            top = topBarHeight + 8.dp,
                            bottom = bottomClearance
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateIllustrationCard(
                        imageRes = R.drawable.img_empty_diary_1797074167164,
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
                        modifier = Modifier.widthIn(max = 460.dp)
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp)
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(
                        start = density.horizontalPadding,
                        end = density.horizontalPadding,
                        top = topBarHeight + 6.dp,
                        bottom = bottomClearance
                    ),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (state.syncError != null) {
                        item(key = "sync_error") {
                            GlassCard(
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.90f),
                                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                                modifier = Modifier.padding(bottom = 10.dp)
                            ) {
                                Text(
                                    text = state.syncError ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    if (state.hasWeekMetadata) {
                        item(key = "week_meta") {
                            GlassCard(modifier = Modifier.padding(bottom = 10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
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
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.upcomingTests.isNotEmpty()) {
                        item(key = "upcoming_tests") {
                            GlassCard(
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                                modifier = Modifier.padding(bottom = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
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
                    }

                    // Telegram-style grouped Day Sections with LazyColumn virtualization
                    state.days.forEachIndexed { dayIndex, day ->
                        item(key = "day_header_${day.dayId}_$dayIndex") {
                            DaySectionHeader(
                                day = day,
                                modifier = Modifier.padding(
                                    top = if (dayIndex == 0) 2.dp else 14.dp,
                                    bottom = 6.dp
                                )
                            )
                        }

                        if (day.lessons.isEmpty()) {
                            item(key = "day_empty_${day.dayId}_$dayIndex") {
                                GlassCard(cornerRadius = 20.dp) {
                                    Text(
                                        text = stringResource(R.string.diary_no_lessons),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            val totalLessons = day.lessons.size
                            itemsIndexed(
                                items = day.lessons,
                                key = { lessonIdx, lesson -> "day_${day.dayId}_${lessonIdx}_${lesson.number}_${lesson.subject}" }
                            ) { lessonIdx, lesson ->
                                val hwKey = "${day.dayId}_${lesson.number}_${lesson.subject}"
                                val isSingle = totalLessons == 1
                                val isFirst = lessonIdx == 0
                                val isLast = lessonIdx == totalLessons - 1
                                val groupShape = when {
                                    isSingle -> RoundedCornerShape(20.dp)
                                    isFirst -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                                    isLast -> RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)
                                    else -> RectangleShape
                                }

                                GlassCard(
                                    shapeOverride = groupShape,
                                    borderColor = Color.Transparent,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    DiaryLessonRow(
                                        lesson = lesson,
                                        isCompleted = state.completedHomeworkKeys.contains(hwKey),
                                        onToggleHomework = { viewModel.toggleHomeworkCompleted(hwKey) }
                                    )
                                    if (!isLast) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(
                                                start = if (density.isCompact) 50.dp else 58.dp,
                                                end = density.rowHorizontalPadding
                                            ),
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Pinned Telegram-style floating top bar (transparent at rest, frosted when scrolled)
        LiquidGlassTopBar(
            isScrolled = isScrolled,
            onHeightMeasured = { measured -> topBarHeight = measured },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(2f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = density.horizontalPadding, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.diary_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (weekRangeLabel != null) {
                        Text(
                            text = weekRangeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (state.isSyncing) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                } else {
                    IconButton(
                        onClick = { viewModel.sync(force = true) },
                        modifier = Modifier.testTag("diary_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.common_refresh),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Quarter Tabs
            val defaultQuarters = listOf(
                QuarterTab("1", stringResource(R.string.cal_quarter_label, 1), isCurrent = true),
                QuarterTab("2", stringResource(R.string.cal_quarter_label, 2), isCurrent = false),
                QuarterTab("3", stringResource(R.string.cal_quarter_label, 3), isCurrent = false),
                QuarterTab("4", stringResource(R.string.cal_quarter_label, 4), isCurrent = false)
            )
            val quartersToDisplay = state.quarters.ifEmpty { defaultQuarters }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = density.horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quartersToDisplay.forEach { quarter ->
                    val selected = quarter.id == state.selectedQuarterId ||
                        (state.selectedQuarterId == null && quarter.isCurrent)
                    TelegramPillChip(
                        selected = selected,
                        label = quarter.label,
                        onClick = { viewModel.selectQuarter(quarter.id) },
                        modifier = Modifier.testTag("diary_quarter_${quarter.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Persistent Liquid Glass Week Switcher Bar (quarter-bounded + jump to current quarter/week)
            val switcherOuterRadius = 18.dp
            val switcherInset = 4.dp
            val switcherInnerRadius = remember { concentricRadius(switcherOuterRadius, switcherInset) }
            val switcherGlassFill = if (appearance.powerSavingMode) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = if (appearance.isDark) 0.88f else 0.92f)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = density.horizontalPadding, end = density.horizontalPadding, bottom = 8.dp)
                    .liquidGlassSurface(
                        cornerRadius = switcherOuterRadius,
                        glassFill = switcherGlassFill,
                        tintColor = MaterialTheme.colorScheme.primary,
                        isDark = appearance.isDark,
                        powerSavingMode = appearance.powerSavingMode,
                        shader = weekGlassShader,
                        outlineColor = MaterialTheme.colorScheme.outlineVariant
                    )
                    .clip(RoundedCornerShape(switcherOuterRadius))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (density.isCompact) 4.dp else 5.dp, vertical = switcherInset),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val canPrev = state.canPrevWeek && !state.isSyncing
                    val canNext = state.canNextWeek && !state.isSyncing
                    val showBackToCurrent = !state.isOnCurrentQuarterAndWeek

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(switcherInnerRadius))
                            .clickable(enabled = canPrev) { viewModel.loadPrevWeek() }
                            .alpha(if (canPrev) 1f else 0.35f)
                            .padding(horizontal = if (density.isCompact) 6.dp else 10.dp, vertical = 8.dp)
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
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(switcherInnerRadius))
                            .background(
                                if (showBackToCurrent) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)
                                }
                            )
                            .clickable(enabled = showBackToCurrent && !state.isSyncing) {
                                viewModel.loadCurrentWeek()
                            }
                            .padding(horizontal = if (density.isCompact) 6.dp else 10.dp, vertical = 7.dp)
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
                                fontSize = 11.sp,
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
                            .clip(RoundedCornerShape(switcherInnerRadius))
                            .clickable(enabled = canNext) { viewModel.loadNextWeek() }
                            .alpha(if (canNext) 1f else 0.35f)
                            .padding(horizontal = if (density.isCompact) 6.dp else 10.dp, vertical = 8.dp)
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
                style = MaterialTheme.typography.labelMedium,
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
    onToggleHomework: () -> Unit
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
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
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
                        imageVector = Icons.Default.MenuBook,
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
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .clickable {
                                        openExternalUrl(context, link)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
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
            Checkbox(
                checked = isCompleted,
                onCheckedChange = { onToggleHomework() }
            )
        }

        val markDisplay = lesson.mark ?: lesson.grade?.toString()
        if (!markDisplay.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(4.dp))
            MarkBadge(markText = markDisplay, sizeDp = density.badgeSize)
        } else if (lesson.isAbsent) {
            Spacer(modifier = Modifier.width(4.dp))
            MarkBadge(markText = "Н", sizeDp = density.badgeSize)
        }
    }
}
