package by.schoolbypro.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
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
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.domain.BelarusSchoolCalendar
import by.schoolbypro.domain.model.DayWithLessons
import by.schoolbypro.domain.model.QuarterMarkFeedItem
import by.schoolbypro.forecast.GradeForecastCalculator
import by.schoolbypro.ui.components.AnimatedGpaValue
import by.schoolbypro.ui.components.VerificationNeededBanner
import by.schoolbypro.ui.components.GlassAction
import by.schoolbypro.ui.components.LiquidGlassActionGroup
import by.schoolbypro.ui.components.AppleChecklistButton
import by.schoolbypro.ui.components.AppleGroupedDivider
import by.schoolbypro.ui.components.AppleLargeTitleHeader
import by.schoolbypro.ui.components.AppleStatusPill
import by.schoolbypro.ui.components.CaptchaDialog
import by.schoolbypro.ui.components.GlassCard
import by.schoolbypro.ui.components.LiquidGlassIconButton
import by.schoolbypro.ui.components.LiquidGlassPullIndicator
import by.schoolbypro.ui.components.LiquidGlassTopBar
import by.schoolbypro.ui.components.LiquidGlassTopTitlePill
import by.schoolbypro.ui.components.MarkBadge
import by.schoolbypro.ui.components.QuarterProgressChart
import by.schoolbypro.ui.components.openExternalUrl
import by.schoolbypro.ui.components.rememberBottomBarClearance
import by.schoolbypro.ui.components.rememberHeaderCollapseFraction
import by.schoolbypro.ui.components.rememberLiquidPressProgress
import by.schoolbypro.ui.components.rememberLiquidPressState
import by.schoolbypro.ui.components.rememberTopBarFallbackClearance
import by.schoolbypro.ui.components.trackLiquidPress
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.InterFontFamily
import by.schoolbypro.ui.theme.getGradeColor
import by.schoolbypro.ui.theme.withTabularNumerals
import by.schoolbypro.ui.viewmodel.HomeViewModel
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import by.schoolbypro.ui.icons.AppIcons
import androidx.compose.runtime.CompositionLocalProvider
import by.schoolbypro.ui.components.LocalGlassChromeHaze
import by.schoolbypro.ui.components.LocalGlassContentBackdrop
import by.schoolbypro.ui.components.LocalTabBarMinimizeState
import by.schoolbypro.ui.components.rememberCombinedScreenBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.haze

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    sessionStorage: SessionStorage,
    onSyncCookies: (String) -> Unit,
    onOpenNews: () -> Unit,
    onOpenDiary: () -> Unit = {},
    onOpenSubjects: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val appearance = LocalAppearance.current
    val density = LocalUiDensity.current
    val syncErrorText = state.syncErrorRes?.let { stringResource(it) } ?: state.syncError
    var allMarksExpanded by rememberSaveable { mutableStateOf(false) }

    state.captchaUrl?.takeIf { state.showCaptchaDialog }?.let { captchaUrl ->
        CaptchaDialog(
            captchaUrl = captchaUrl,
            sessionStorage = sessionStorage,
            onSyncCookies = onSyncCookies,
            onSolved = { viewModel.onCaptchaSolved(it) },
            onDismiss = { viewModel.dismissCaptcha() }
        )
    }

    val currentHour = LocalTime.now().hour
    val greetingRes = remember(currentHour) {
        when (currentHour) {
            in 5..11 -> R.string.home_greeting_morning
            in 12..17 -> R.string.home_greeting_day
            else -> R.string.home_greeting_evening
        }
    }
    val studentName = state.studentName?.replace(Regex("""\s*,\s*\d{1,2}\b.*$"""), "")?.takeIf { it.isNotBlank() }
    val greetingTitle = if (studentName != null) {
        "${stringResource(greetingRes)}, $studentName"
    } else {
        stringResource(greetingRes)
    }
    val syncText = if (state.lastSyncTimestamp > 0L) {
        val formatted = remember(state.lastSyncTimestamp) {
            Instant.ofEpochMilli(state.lastSyncTimestamp)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm, dd.MM", Locale.getDefault()))
        }
        stringResource(R.string.home_updated_ago, formatted)
    } else {
        stringResource(R.string.home_offline_cache)
    }
    val classBadge = state.className?.takeIf { it.isNotBlank() }
    val headerSubtitle = if (classBadge != null) "$classBadge • $syncText" else syncText

    val newMarks = remember(state.quarterMarksFeed) {
        state.quarterMarksFeed.filter { it.isNew }
    }
    val otherMarks = remember(state.quarterMarksFeed) {
        state.quarterMarksFeed.filter { !it.isNew }
    }

    val bottomClearance = rememberBottomBarClearance()
    val fallbackTopClearance = rememberTopBarFallbackClearance(56.dp)
    var topBarHeight by remember { mutableStateOf(fallbackTopClearance) }
    val listState = rememberLazyListState()
    val topBarHaze = LocalGlassChromeHaze.current
    val tabBarMinimizeConnection = LocalTabBarMinimizeState.current?.connection
    val pullRefreshState = rememberPullToRefreshState()
    val collapseFraction = rememberHeaderCollapseFraction(listState)
    val listLayerBackdrop = rememberLayerBackdrop()
    val screenBackdrop = rememberCombinedScreenBackdrop(listLayerBackdrop)

    Box(modifier = Modifier.fillMaxSize()) {
        var userRefresh by androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(false)
        }
        androidx.compose.runtime.LaunchedEffect(state.isSyncing) {
            if (!state.isSyncing) userRefresh = false
        }
        val pulled = userRefresh && state.isSyncing
        val refreshShift by androidx.compose.animation.core.animateDpAsState(
            targetValue = if (pulled) 56.dp else 0.dp,
            label = "refresh_shift"
        )
        PullToRefreshBox(
            isRefreshing = pulled,
            onRefresh = { userRefresh = true; viewModel.refresh(force = true) },
            modifier = Modifier.fillMaxSize(),
            state = pullRefreshState,
            indicator = {
                LiquidGlassPullIndicator(
                    state = pullRefreshState,
                    isRefreshing = pulled,
                    backdrop = screenBackdrop
                )
            }
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .layerBackdrop(listLayerBackdrop)
                .graphicsLayer { translationY = refreshShift.toPx() }
                .then(if (topBarHaze != null) Modifier.haze(topBarHaze) else Modifier)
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
                    title = greetingTitle,
                    subtitle = headerSubtitle,
                    badgeText = if (state.isDemoMode) stringResource(R.string.demo_mode_badge) else null,
                    collapseFraction = collapseFraction
                )
            }

            if (state.verificationNeeded && state.captchaUrl != null) {
                item(key = "verification_needed") {
                    VerificationNeededBanner(onVerify = { viewModel.requestVerification() })
                }
            }

            if (syncErrorText != null && !state.verificationNeeded) {
                item(key = "sync_error") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                    ) {
                        Text(
                            text = syncErrorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        )
                    }
                }
            }

            // Belarus Calendar Countdown & Quarter Status
            item(key = "calendar_status") {
                CalendarStatusCard(status = state.calendarStatus)
            }

            // Quarter GPA Card + Live Weekly Progress Indicator + Chart
            item(key = "gpa_card") {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenSubjects
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(density.cardPadding + 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.home_quarter_gpa),
                                    style = MaterialTheme.typography.labelMedium,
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
                                AnimatedVisibility(
                                    visible = state.isPrefetchingWeeks ||
                                        (state.isSyncing && state.overallAverage == 0.0),
                                    enter = if (appearance.reduceMotion) androidx.compose.animation.EnterTransition.None
                                        else androidx.compose.animation.fadeIn(tween(150)),
                                    exit = if (appearance.reduceMotion) androidx.compose.animation.ExitTransition.None
                                        else androidx.compose.animation.fadeOut(tween(150))
                                ) {
                                    Column {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        AppleStatusPill(
                                            text = stringResource(
                                                if (state.isPrefetchingWeeks) {
                                                    R.string.home_prefetching_weeks
                                                } else {
                                                    R.string.home_loading_marks
                                                }
                                            ),
                                            isLoading = false
                                        )
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (state.overallAverage > 0.0) {
                                    val rounded = state.overallAverage.roundToInt().coerceIn(1, 10)
                                    Box(
                                        modifier = Modifier
                                            .size(if (density.isCompact) 44.dp else 48.dp)
                                            .clip(CircleShape)
                                            .background(getGradeColor(rounded)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$rounded",
                                            color = Color.White,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (density.isCompact) 17.sp else 19.sp
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = AppIcons.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.tab_subjects),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (state.quarterMarksFeed.isNotEmpty() || state.overallAverage > 0.0) {
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Crossfade(
                                targetState = state.gpaTrend,
                                animationSpec = if (appearance.reduceMotion) androidx.compose.animation.core.tween(0) else androidx.compose.animation.core.tween(260),
                                label = "home_gpa_chart_crossfade"
                            ) { trend ->
                                QuarterProgressChart(
                                    points = trend,
                                    compactHeight = 94.dp
                                )
                            }
                        }
                    }
                }
            }

            if (state.atRiskSubjects.isNotEmpty()) {
                item(key = "at_risk_card") {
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
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.home_at_risk_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.home_at_risk_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            state.atRiskSubjects.forEach { subject ->
                                Text(
                                    text = "• ${subject.subject}: ${subject.grades.size}/${GradeForecastCalculator.MIN_MARKS_FOR_ATTESTATION}",
                                    style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // Today's Schedule + Marks posted today
            item(key = "today_header") {
                SectionHeader(
                    title = stringResource(R.string.home_today_title),
                    subtitle = state.todayDay?.label,
                    onClick = onOpenDiary
                )
            }

            val todayDay = state.todayDay
            if (todayDay == null || todayDay.lessons.isEmpty()) {
                item(key = "today_empty") {
                    InlineEmptyPillCard(
                        icon = AppIcons.CalendarToday,
                        text = stringResource(
                            if (state.isSyncing) R.string.home_loading_lessons else R.string.home_no_lessons_today
                        ),
                        isLoading = state.isSyncing
                    )
                }
            } else {
                item(key = "today_schedule") {
                    HomeDayScheduleCard(
                        day = todayDay,
                        completedKeys = state.completedHomeworkKeys,
                        onToggleHomework = { viewModel.toggleHomeworkCompleted(it) },
                        testTagPrefix = "home_today"
                    )
                }
            }

            // Tomorrow's Homework
            item(key = "tomorrow_header") {
                SectionHeader(
                    title = stringResource(R.string.home_tomorrow_title),
                    subtitle = state.tomorrowDay?.label,
                    onClick = onOpenDiary
                )
            }

            val tomorrowDay = state.tomorrowDay
            if (tomorrowDay == null || tomorrowDay.lessons.isEmpty()) {
                item(key = "tomorrow_empty") {
                    InlineEmptyPillCard(
                        icon = AppIcons.MenuBook,
                        text = stringResource(
                            if (state.isSyncing) R.string.home_loading_lessons else R.string.home_no_hw_tomorrow
                        ),
                        isLoading = state.isSyncing
                    )
                }
            } else {
                item(key = "tomorrow_schedule") {
                    HomeDayScheduleCard(
                        day = tomorrowDay,
                        completedKeys = state.completedHomeworkKeys,
                        onToggleHomework = { viewModel.toggleHomeworkCompleted(it) },
                        testTagPrefix = "home_tomorrow"
                    )
                }
            }

            // Marks Section Header
            item(key = "marks_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.home_marks_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (state.unseenNewMarksCount > 0) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "+${state.unseenNewMarksCount}",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (state.unseenNewMarksCount > 0) {
                        val readAllPress = rememberLiquidPressState()
                        val readAllProgress = rememberLiquidPressProgress(
                            pressState = readAllPress,
                            label = "home_mark_all_read_press"
                        )
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .graphicsLayer {
                                    val s = 1f + 0.06f * readAllProgress
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(RoundedCornerShape(50))
                                .background(
                                    MaterialTheme.colorScheme.primary.copy(
                                        alpha = (if (appearance.isDark) 0.18f else 0.10f) * readAllProgress
                                    )
                                )
                                .trackLiquidPress(readAllPress, insideScrollable = true)
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) { viewModel.markAllMarksSeen() }
                                .padding(horizontal = 10.dp)
                                .testTag("home_mark_all_read_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = AppIcons.DoneAll,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.home_mark_read_all),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (state.quarterMarksFeed.isEmpty()) {
                item(key = "marks_empty") {
                    InlineEmptyPillCard(
                        icon = AppIcons.School,
                        text = stringResource(
                            if (state.isSyncing) R.string.home_loading_marks else R.string.home_no_marks_yet
                        ),
                        isLoading = state.isSyncing
                    )
                }
            } else {
                if (newMarks.isNotEmpty()) {
                    items(
                        items = newMarks,
                        key = { it.key }
                    ) { markItem ->
                        QuarterMarkFeedRow(
                            item = markItem,
                            modifier = if (appearance.reduceMotion) Modifier else Modifier.animateItem(),
                            onClick = { viewModel.markSingleMarkSeen(markItem.key) }
                        )
                    }
                }

                if (otherMarks.isNotEmpty()) {
                    item(key = "marks_dropdown_toggle") {
                        val chevronRotation by animateFloatAsState(
                            targetValue = if (allMarksExpanded) 180f else 0f,
                            animationSpec = if (appearance.reduceMotion) tween(0) else spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "marks_dropdown_chevron"
                        )
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_marks_dropdown_toggle"),
                            cornerRadius = 22.dp,
                            onClick = { allMarksExpanded = !allMarksExpanded }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when {
                                            allMarksExpanded -> stringResource(R.string.home_marks_hide)
                                            newMarks.isNotEmpty() -> stringResource(R.string.home_marks_show_rest, otherMarks.size)
                                            else -> stringResource(R.string.home_marks_show_all, otherMarks.size)
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    AnimatedVisibility(
                                        visible = !allMarksExpanded,
                                        enter = if (appearance.reduceMotion) EnterTransition.None else fadeIn(tween(150)),
                                        exit = if (appearance.reduceMotion) ExitTransition.None else fadeOut(tween(120)),
                                        label = "marks_preview_badges"
                                    ) {
                                        Column {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            @OptIn(ExperimentalLayoutApi::class)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                otherMarks.take(5).forEach { preview ->
                                                    MarkBadge(markText = preview.markDisplay, sizeDp = 28.dp)
                                                }
                                            }
                                        }
                                    }
                                }
                                Icon(
                                    imageVector = AppIcons.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                                )
                            }
                        }
                    }

                    items(
                        items = otherMarks,
                        key = { it.key }
                    ) { markItem ->
                        // One uniform fade for the whole expansion instead of a per-row
                        // spring cascade; collapse fades and folds the list away.
                        AnimatedVisibility(
                            visible = allMarksExpanded,
                            enter = if (appearance.reduceMotion) EnterTransition.None else fadeIn(tween(150)),
                            exit = if (appearance.reduceMotion) ExitTransition.None else
                                fadeOut(tween(120)) + shrinkVertically(tween(180)),
                            label = "other_mark_${markItem.key}"
                        ) {
                            QuarterMarkFeedRow(
                                item = markItem,
                                onClick = {
                                    if (markItem.isNew) {
                                        viewModel.markSingleMarkSeen(markItem.key)
                                    }
                                }
                            )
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
                isLoading = state.isSyncing || state.isPrefetchingWeeks,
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
                            title = greetingTitle,
                            badgeText = if (state.isDemoMode) stringResource(R.string.demo_mode_badge) else null,
                            collapseFraction = collapseFraction
                        )
                    }

                    LiquidGlassActionGroup(
                        actions = listOf(
                            GlassAction(
                                icon = AppIcons.Newspaper,
                                contentDescription = stringResource(R.string.home_news_btn),
                                onClick = onOpenNews,
                                testTag = "home_news_button"
                            ),
                            GlassAction(
                                icon = AppIcons.Refresh,
                                contentDescription = stringResource(R.string.common_refresh),
                                onClick = { viewModel.refresh(force = true) },
                                testTag = "home_refresh_button"
                            )
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarStatusCard(status: BelarusSchoolCalendar.SchoolCalendarStatus) {
    val appearance = LocalAppearance.current
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd.MM") }
    val holidayName = when (status.holidayType) {
        BelarusSchoolCalendar.HolidayType.AUTUMN -> stringResource(R.string.cal_holiday_autumn)
        BelarusSchoolCalendar.HolidayType.WINTER -> stringResource(R.string.cal_holiday_winter)
        BelarusSchoolCalendar.HolidayType.SPRING -> stringResource(R.string.cal_holiday_spring)
        BelarusSchoolCalendar.HolidayType.EXTRA_WINTER -> stringResource(R.string.cal_holiday_extra_winter)
        BelarusSchoolCalendar.HolidayType.SUMMER -> stringResource(R.string.cal_holiday_summer)
        null -> ""
    }

    val headline = when (status.phase) {
        BelarusSchoolCalendar.AcademicPhase.QUARTER ->
            stringResource(R.string.cal_quarter_label, status.quarterNumber ?: 1)
        BelarusSchoolCalendar.AcademicPhase.HOLIDAYS,
        BelarusSchoolCalendar.AcademicPhase.EXTRA_WINTER_BREAK_1_2,
        BelarusSchoolCalendar.AcademicPhase.SUMMER_HOLIDAYS -> holidayName
        BelarusSchoolCalendar.AcademicPhase.EXAMS_9_11 ->
            pluralStringResource(
                R.plurals.cal_exams_9_11,
                status.daysRemaining.toInt(),
                status.gradeLevel ?: 9,
                status.daysRemaining
            )
        BelarusSchoolCalendar.AcademicPhase.FIELD_CAMP_10 ->
            stringResource(R.string.cal_camp_10_title)
    }

    val subline = when (status.phase) {
        BelarusSchoolCalendar.AcademicPhase.QUARTER ->
            if (status.daysRemaining.toInt() == 0) {
                stringResource(R.string.cal_quarter_last_day, status.quarterNumber ?: 1)
            } else pluralStringResource(
                R.plurals.cal_days_to_quarter_end,
                status.daysRemaining.toInt(),
                status.quarterNumber ?: 1,
                status.daysRemaining
            )
        BelarusSchoolCalendar.AcademicPhase.HOLIDAYS,
        BelarusSchoolCalendar.AcademicPhase.EXTRA_WINTER_BREAK_1_2,
        BelarusSchoolCalendar.AcademicPhase.SUMMER_HOLIDAYS ->
            pluralStringResource(
                R.plurals.cal_days_to_new_quarter,
                status.daysRemaining.toInt(),
                status.nextQuarterNumber ?: 1,
                status.daysRemaining
            )
        BelarusSchoolCalendar.AcademicPhase.EXAMS_9_11 ->
            "${status.phaseStart.format(dateFormatter)} – ${status.phaseEnd.format(dateFormatter)}"
        BelarusSchoolCalendar.AcademicPhase.FIELD_CAMP_10 ->
            stringResource(R.string.cal_camp_10_desc, status.phaseEnd.format(dateFormatter))
    }

    val animatedProgress by animateFloatAsState(
        targetValue = status.progressFraction,
        animationSpec = if (appearance.reduceMotion) tween(0) else tween(450),
        label = "calendar_progress"
    )

    val density = LocalUiDensity.current

    GlassCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    ) {
        Column(modifier = Modifier.padding(density.cardPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (status.phase == BelarusSchoolCalendar.AcademicPhase.FIELD_CAMP_10 ||
                                status.phase == BelarusSchoolCalendar.AcademicPhase.EXAMS_9_11
                            ) AppIcons.School else AppIcons.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subline,
                            style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${status.phaseStart.format(dateFormatter)}–${status.phaseEnd.format(dateFormatter)}",
                        style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                strokeCap = StrokeCap.Round
            )

            if (status.phase == BelarusSchoolCalendar.AcademicPhase.QUARTER && status.quarterNumber == 4) {
                val grade = status.gradeLevel
                if (grade == 9 || grade == 11) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.cal_grad_25_may, grade),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                } else if (grade == 10) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.cal_camp_10_upcoming),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null
) {
    val appearance = LocalAppearance.current
    val headerPress = rememberLiquidPressState()
    val pressProgress = rememberLiquidPressProgress(
        pressState = headerPress,
        enabled = onClick != null,
        label = "section_header_press"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = 1f - 0.014f * pressProgress
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(10.dp))
            .background(
                MaterialTheme.colorScheme.primary.copy(
                    alpha = (if (appearance.isDark) 0.14f else 0.08f) * pressProgress
                )
            )
            .then(
                if (onClick != null) {
                    Modifier
                        // Navigating header row: guarantee a 48.dp touch target even when
                        // the title + subtitle text is shorter.
                        .heightIn(min = 48.dp)
                        .trackLiquidPress(headerPress, insideScrollable = true)
                        .clickable(
                            onClick = onClick,
                            role = androidx.compose.ui.semantics.Role.Button
                        )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
            if (onClick != null) {
                Icon(
                    imageVector = AppIcons.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer {
                            translationX = 3.dp.toPx() * pressProgress
                        }
                )
            }
        }
    }
}

@Composable
private fun HomeDayScheduleCard(
    day: DayWithLessons,
    completedKeys: Set<String>,
    onToggleHomework: (String) -> Unit,
    testTagPrefix: String
) {
    val hwLessons = remember(day.lessons) { day.lessons.filter { !it.homework.isNullOrBlank() } }
    val doneCount = remember(hwLessons, completedKeys) {
        hwLessons.count { completedKeys.contains("${day.dayId}_${it.number}_${it.subject}") }
    }

    GlassCard {
        Column(modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
            if (hwLessons.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.home_hw_progress, doneCount, hwLessons.size),
                    style = MaterialTheme.typography.labelMedium.withTabularNumerals(),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                )
            }

            day.lessons.forEachIndexed { index, lesson ->
                val hwKey = "${day.dayId}_${lesson.number}_${lesson.subject}"
                val isCompleted = completedKeys.contains(hwKey)
                HomeLessonRow(
                    lesson = lesson,
                    isCompleted = isCompleted,
                    onToggleHomework = { onToggleHomework(hwKey) },
                    checkboxTag = "${testTagPrefix}_hw_checkbox_${index}"
                )
                if (index < day.lessons.lastIndex) {
                    AppleGroupedDivider(insetStart = 58.dp, insetEnd = 16.dp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeLessonRow(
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

        Spacer(modifier = Modifier.width(10.dp))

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
                        imageVector = AppIcons.MenuBook,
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
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(
                                        onClick = { openExternalUrl(context, link) },
                                        role = androidx.compose.ui.semantics.Role.Button
                                    ),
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
                                        imageVector = AppIcons.OpenInNew,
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
                        fontSize = 11.sp,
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

@Composable
private fun QuarterMarkFeedRow(
    item: QuarterMarkFeedItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val density = LocalUiDensity.current
    GlassCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = density.rowHorizontalPadding, vertical = density.rowVerticalPadding + 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MarkBadge(
                markText = item.markDisplay,
                isNew = item.isNew,
                sizeDp = density.badgeSize + 2.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.subject,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val dateCaption = item.dayLabel ?: item.dateIso
                if (!dateCaption.isNullOrBlank()) {
                    Text(
                        text = dateCaption,
                        style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (item.isNew) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.home_mark_new),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineEmptyPillCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    isLoading: Boolean = false
) {
    val density = LocalUiDensity.current
    GlassCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = density.rowHorizontalPadding, vertical = density.cardPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                // No spinner here: the single sync indicator on Home is the thin
                // loading bar under the top bar. This tile only changes its label.
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = if (isLoading) 0.55f else 1f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
