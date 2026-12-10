package by.schoolbypro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import by.schoolbypro.domain.model.SubjectSummary
import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.forecast.GradeForecastCalculator
import by.schoolbypro.ui.theme.getGradeColor
import by.schoolbypro.ui.viewmodel.AnalyticsViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    viewModel: AnalyticsViewModel
) {
    val state by viewModel.uiState.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Аналитика и Прогноз", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            // View Mode Switcher
            TabRow(
                selectedTabIndex = if (state.showTermMarksTab) 1 else 0,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[if (state.showTermMarksTab) 1 else 0]),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            ) {
                Tab(
                    selected = !state.showTermMarksTab,
                    onClick = { viewModel.setTab(false) },
                    text = { Text("Четверть и прогноз", fontWeight = FontWeight.SemiBold) },
                    icon = { Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = state.showTermMarksTab,
                    onClick = { viewModel.setTab(true) },
                    text = { Text("Табель (Годовые)", fontWeight = FontWeight.SemiBold) },
                    icon = { Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }

            if (state.showTermMarksTab) {
                TermMarksReportCard(state = state, onRefresh = { viewModel.syncTermMarks() })
            } else {
                // Quarters Tabs
                val quartersToDisplay = if (state.quarters.isNotEmpty()) state.quarters else listOf(
                    by.schoolbypro.data.model.QuarterTab("1", "1 четверть", isCurrent = true),
                    by.schoolbypro.data.model.QuarterTab("2", "2 четверть", isCurrent = false),
                    by.schoolbypro.data.model.QuarterTab("3", "3 четверть", isCurrent = false),
                    by.schoolbypro.data.model.QuarterTab("4", "4 четверть", isCurrent = false)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quartersToDisplay.forEach { quarter ->
                        val selected = quarter.id == state.selectedQuarterId || (state.selectedQuarterId == null && quarter.isCurrent)
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectQuarter(quarter.id) },
                            label = { Text(quarter.label) },
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                }

                val hasUnexpandedMarks = remember(state.summaries) {
                    state.summaries.any { summary -> summary.grades.any { it > 10 } }
                }
                val displayOverallAverage = remember(state.summaries, state.overallAverage, hasUnexpandedMarks) {
                    if (!hasUnexpandedMarks) {
                        state.overallAverage
                    } else {
                        val subjectAverages = state.summaries.mapNotNull { summary ->
                            val expanded = GradeForecastCalculator.expandMarks(summary.grades)
                            if (expanded.isNotEmpty()) expanded.average() else null
                        }
                        if (subjectAverages.isNotEmpty()) subjectAverages.average() else state.overallAverage
                    }
                }
                val visibleAtRiskSubjects = remember(state.atRiskSubjects) {
                    state.atRiskSubjects.filter { item ->
                        GradeForecastCalculator.expandMarks(item.grades).size < GradeForecastCalculator.MIN_MARKS_FOR_ATTESTATION
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Overall Average Hero Card
                    item {
                        OverallAverageCard(
                            overallAverage = displayOverallAverage,
                            subjectsCount = state.summaries.size,
                            isSyncingWeeks = state.isSyncingWeeks,
                            onSyncWeeksClick = { viewModel.syncAllWeeks() }
                        )
                    }

                    // Attestation Radar Alert
                    if (visibleAtRiskSubjects.isNotEmpty()) {
                        item {
                            AttestationRadarAlertCard(atRiskSubjects = visibleAtRiskSubjects)
                        }
                    }

                    // Subject Cards
                    items(state.summaries, key = { it.subject }) { summary ->
                        SubjectAnalyticsCard(
                            summary = summary,
                            onSimulateClick = { viewModel.startSimulation(summary) }
                        )
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    // What-If Simulation Bottom Sheet
    if (state.simulationSubject != null) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeSimulation() },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            SimulationBottomSheetContent(
                subject = state.simulationSubject!!,
                simulatedGrades = state.simulatedGrades,
                simulatedAverage = state.simulatedAverage,
                simulatedPredictedMark = state.simulatedPredictedMark,
                onAddGrade = { viewModel.addSimulatedGrade(it) },
                onUndoGrade = { viewModel.removeLastSimulatedGrade() },
                onReset = { viewModel.resetSimulation() },
                onClose = { viewModel.closeSimulation() }
            )
        }
    }
}

@Composable
fun OverallAverageCard(
    overallAverage: Double,
    subjectsCount: Int,
    isSyncingWeeks: Boolean = false,
    onSyncWeeksClick: () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Общий средний балл",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = String.format(Locale.US, "%.2f", overallAverage),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "по $subjectsCount предметам",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )

                if (isSyncingWeeks) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Догрузка недель четверти...",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onSyncWeeksClick,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .height(26.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Синхронизировать всю четверть", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${Math.round(overallAverage)}",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

@Composable
fun AttestationRadarAlertCard(atRiskSubjects: List<SubjectSummary>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Аттестационный радар (Риск н/а)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Внимание: для четвертной аттестации в школах РБ требуется минимум 3 отметки. До аттестации не хватает:",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.height(8.dp))
            atRiskSubjects.forEach { item ->
                val marksCount = GradeForecastCalculator.expandMarks(item.grades).size
                val marksNeeded = maxOf(0, GradeForecastCalculator.MIN_MARKS_FOR_ATTESTATION - marksCount)
                if (marksNeeded > 0) {
                    Text(
                        text = "• ${item.subject}: получено $marksCount/3 (нужно ещё $marksNeeded)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun SubjectAnalyticsCard(
    summary: SubjectSummary,
    onSimulateClick: () -> Unit
) {
    val expandedGrades = remember(summary.grades) {
        GradeForecastCalculator.expandMarks(summary.grades)
    }
    val expandedForecast = remember(expandedGrades, summary.grades) {
        if (expandedGrades.size != summary.grades.size) {
            GradeForecastCalculator.predict(expandedGrades)
        } else null
    }
    val displayAverage = expandedForecast?.average ?: summary.averageGrade
    val displayPredicted = expandedForecast?.roundedMark ?: summary.predictedGrade
    val displayIsAttested = expandedForecast?.isAttested ?: summary.isAttested
    val displayMarksNeeded = expandedForecast?.marksNeededForAttestation ?: summary.marksNeededForAttestation

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.subject,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )

                // Predicted Mark badge
                if (displayPredicted > 0) {
                    val color = if (displayIsAttested) getGradeColor(displayPredicted) else MaterialTheme.colorScheme.error
                    val badgeText = if (displayIsAttested) "Прогноз: $displayPredicted" else "Прогноз: $displayPredicted (н/а)"
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(color.copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = badgeText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = color
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Current Average & Attestation status
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Ср. балл: " + String.format(Locale.US, "%.2f", displayAverage),
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
                )

                if (displayIsAttested) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Аттестован",
                            fontSize = 12.sp,
                            color = Color(0xFF10B981),
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else if (expandedGrades.isNotEmpty()) {
                    Text(
                        text = "Осталось $displayMarksNeeded отм.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // List of grades chips
            if (expandedGrades.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(expandedGrades) { grade ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(getGradeColor(grade)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$grade",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            // Target mark advisor
            if (expandedGrades.isNotEmpty() && displayPredicted in 1..9) {
                val nextTarget = displayPredicted + 1
                val advice10 = remember(expandedGrades, nextTarget) {
                    GradeForecastCalculator.calculateRequiredMarks(expandedGrades, nextTarget, 10)
                }
                val advice9 = remember(expandedGrades, nextTarget) {
                    if (nextTarget <= 9) GradeForecastCalculator.calculateRequiredMarks(expandedGrades, nextTarget, 9) else null
                }
                val adviceText = when {
                    advice10 != null && advice10.marksCountNeeded > 0 && advice9 != null && advice9.marksCountNeeded > 0 -> {
                        val tenWord = if (advice10.marksCountNeeded == 1) "«10»" else "${advice10.marksCountNeeded}x «10»"
                        val nineWord = if (advice9.marksCountNeeded == 1) "«9»" else "${advice9.marksCountNeeded}x «9»"
                        "🎯 До оценки $nextTarget: нужно ещё $tenWord или $nineWord"
                    }
                    advice10 != null && advice10.marksCountNeeded > 0 -> {
                        val count = advice10.marksCountNeeded
                        val word = if (count == 1) "десятку" else if (count in 2..4) "десятки" else "десяток"
                        "🎯 До оценки $nextTarget: нужно ещё $count $word"
                    }
                    else -> null
                }
                if (adviceText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = adviceText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // What-if simulator button
            OutlinedButton(
                onClick = onSimulateClick,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.Default.Calculate,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Симулятор оценки (Что если?)", fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun SimulationBottomSheetContent(
    subject: SubjectSummary,
    simulatedGrades: List<Int>,
    simulatedAverage: Double,
    simulatedPredictedMark: Int,
    onAddGrade: (Int) -> Unit,
    onUndoGrade: () -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit
) {
    val expandedOriginalGrades = remember(subject.grades) {
        GradeForecastCalculator.expandMarks(subject.grades)
    }
    val expandedSimulatedGrades = remember(simulatedGrades) {
        GradeForecastCalculator.expandMarks(simulatedGrades)
    }
    val originalForecast = remember(expandedOriginalGrades, subject.grades) {
        if (expandedOriginalGrades.size != subject.grades.size) {
            GradeForecastCalculator.predict(expandedOriginalGrades)
        } else null
    }
    val simulatedForecast = remember(expandedSimulatedGrades, simulatedGrades) {
        if (expandedSimulatedGrades.size != simulatedGrades.size) {
            GradeForecastCalculator.predict(expandedSimulatedGrades)
        } else null
    }
    val displayOriginalAverage = originalForecast?.average ?: subject.averageGrade
    val displayOriginalPredicted = originalForecast?.roundedMark ?: subject.predictedGrade
    val displaySimulatedAverage = simulatedForecast?.average ?: simulatedAverage
    val displaySimulatedPredicted = simulatedForecast?.roundedMark ?: simulatedPredictedMark

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Text(
            text = "Симулятор: ${subject.subject}",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Compare Current vs Simulated
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Было", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text(
                    String.format(Locale.US, "%.2f", displayOriginalAverage),
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp
                )
                Text("Итог: $displayOriginalPredicted", fontSize = 14.sp)
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(50.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Станет", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                Text(
                    String.format(Locale.US, "%.2f", displaySimulatedAverage),
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Итог: $displaySimulatedPredicted",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = getGradeColor(displaySimulatedPredicted)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Smart Goal Advisor in Simulator
        val nextTarget = (displayOriginalPredicted + 1).coerceAtMost(10)
        if (expandedOriginalGrades.isNotEmpty() && nextTarget > displayOriginalPredicted) {
            val advice10 = GradeForecastCalculator.calculateRequiredMarks(expandedOriginalGrades, nextTarget, 10)
            val advice9 = if (nextTarget <= 9) GradeForecastCalculator.calculateRequiredMarks(expandedOriginalGrades, nextTarget, 9) else null
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "🎯 Цель: повышение до $nextTarget",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val parts = listOfNotNull(
                        advice10?.let { "${it.marksCountNeeded}x «10»" },
                        advice9?.let { "${it.marksCountNeeded}x «9»" }
                    )
                    Text(
                        text = "Для повышения четвертной нужно: ${parts.joinToString(" или ")}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Simulated grades chips
        Text(
            text = "Отметки с учетом моделирования (${expandedSimulatedGrades.size} шт.):",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(expandedSimulatedGrades.size) { index ->
                val grade = expandedSimulatedGrades[index]
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(getGradeColor(grade)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$grade",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(text = "Добавить виртуальную отметку:", fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(8.dp))

        // Row 1: High grades 6..10
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(10, 9, 8, 7, 6).forEach { mark ->
                Button(
                    onClick = { onAddGrade(mark) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = getGradeColor(mark))
                ) {
                    Text("$mark", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Row 2: Lower grades 1..5
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(5, 4, 3, 2, 1).forEach { mark ->
                Button(
                    onClick = { onAddGrade(mark) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = getGradeColor(mark))
                ) {
                    Text("$mark", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onUndoGrade,
                enabled = simulatedGrades.size > subject.grades.size,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Отменить")
            }

            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Сброс")
            }

            Button(
                onClick = onClose,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Готово")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun TermMarksReportCard(
    state: by.schoolbypro.ui.viewmodel.AnalyticsUiState,
    onRefresh: () -> Unit
) {
    // Memoize displayItems to avoid heavy allocation during scrolling
    val displayItems: List<TermMarkItem> = remember(state.termMarks, state.summaries) {
        if (state.termMarks.isNotEmpty()) {
            state.termMarks
        } else {
            state.summaries.map { summary ->
                TermMarkItem(
                    subject = summary.subject,
                    quarter1 = summary.predictedGrade.takeIf { it > 0 }?.toString()
                )
            }
        }
    }

    // Memoize annual average calculation
    val annualAverage = remember(displayItems, state.overallAverage) {
        val allNumericMarks = displayItems.flatMap { item ->
            listOfNotNull(
                item.yearMark,
                item.finalMark,
                item.quarter1,
                item.quarter2,
                item.quarter3,
                item.quarter4
            ).flatMap { GradeForecastCalculator.parseMarkString(it) }
        }
        if (allNumericMarks.isNotEmpty()) allNumericMarks.average() else state.overallAverage
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Summary Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Табель успеваемости",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Средний балл: ${String.format(Locale.US, "%.2f", annualAverage)}",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                        Text(
                            text = "Предметов: ${displayItems.size}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                        )
                    }

                    if (state.isSyncingTermMarks) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        androidx.compose.material3.IconButton(onClick = onRefresh) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Обновить табель",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        if (displayItems.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Отметки за четверти ещё не выставлены",
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
            }
        } else {
            items(displayItems, key = { it.subject }) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = item.subject,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val quarterMarks = remember(item) {
                            listOfNotNull(
                                item.quarter1,
                                item.quarter2,
                                item.quarter3,
                                item.quarter4
                            ).flatMap { GradeForecastCalculator.parseMarkString(it) }
                        }
                        val predictedYear = remember(quarterMarks, item.yearMark) {
                            if (item.yearMark == null && quarterMarks.isNotEmpty()) {
                                GradeForecastCalculator.predictAnnual(quarterMarks)?.predictedYearMark?.let { "~$it" }
                            } else null
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TermChip(label = "I четв", mark = item.quarter1)
                            TermChip(label = "II четв", mark = item.quarter2)
                            TermChip(label = "III четв", mark = item.quarter3)
                            TermChip(label = "IV четв", mark = item.quarter4)
                            TermChip(
                                label = if (item.yearMark == null && predictedYear != null) "Год (прогноз)" else "Год",
                                mark = item.yearMark ?: predictedYear,
                                isHighlighted = true
                            )
                            if (item.examMark != null) {
                                TermChip(label = "Экз", mark = item.examMark)
                            }
                            if (item.finalMark != null) {
                                TermChip(label = "Итог", mark = item.finalMark, isHighlighted = true)
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
fun TermChip(label: String, mark: String?, isHighlighted: Boolean = false) {
    val markInt = mark?.let { m ->
        val parsed = GradeForecastCalculator.parseMarkString(m)
        if (parsed.isNotEmpty()) Math.round(parsed.average()).toInt() else null
    }
    val bgColor = when {
        markInt != null -> getGradeColor(markInt).copy(alpha = if (isHighlighted) 0.9f else 0.15f)
        isHighlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val textColor = when {
        markInt != null && isHighlighted -> Color.White
        markInt != null -> getGradeColor(markInt)
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = if (isHighlighted && markInt != null) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = mark ?: "—",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}
