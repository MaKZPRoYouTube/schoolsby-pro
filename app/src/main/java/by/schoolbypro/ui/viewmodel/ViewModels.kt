package by.schoolbypro.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.data.repository.SchoolsByRepository
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.domain.BelarusSchoolCalendar
import by.schoolbypro.domain.model.DayWithLessons
import by.schoolbypro.domain.model.GpaTrendPoint
import by.schoolbypro.domain.model.QuarterMarkFeedItem
import by.schoolbypro.domain.model.SubjectSummary
import by.schoolbypro.forecast.GradeForecastCalculator
import by.schoolbypro.ui.theme.AccentPalette
import by.schoolbypro.ui.theme.MarkStyle
import by.schoolbypro.ui.theme.ThemeMode
import by.schoolbypro.worker.DiarySyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

// ---------------- SETTINGS & APPEARANCE ----------------
data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.AZURE,
    val markStyle: MarkStyle = MarkStyle.GLASS_SQUIRCLE,
    val powerSavingMode: Boolean = false,
    val languageCode: String = "ru",
    val autoSyncEnabled: Boolean = true,
    val pupilName: String? = null,
    val schoolName: String? = null,
    val className: String? = null,
    val pupilId: String? = null,
    val subdomain: String? = null,
    val isRefreshingProfile: Boolean = false
)

class SettingsViewModel(
    private val sessionStorage: SessionStorage,
    private val repository: SchoolsByRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(loadFromStorage())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private fun loadFromStorage(): SettingsUiState {
        return SettingsUiState(
            themeMode = ThemeMode.fromId(sessionStorage.getThemeMode()),
            accentPalette = AccentPalette.fromId(sessionStorage.getAccentId()),
            markStyle = MarkStyle.fromId(sessionStorage.getMarkStyleId()),
            powerSavingMode = sessionStorage.isPowerSavingEnabled(),
            languageCode = sessionStorage.getLanguageCode(),
            autoSyncEnabled = sessionStorage.isAutoSyncEnabled(),
            pupilName = sessionStorage.getPupilName(),
            schoolName = sessionStorage.getSchoolName(),
            className = sessionStorage.getClassName(),
            pupilId = sessionStorage.getPupilId(),
            subdomain = sessionStorage.getSubdomain()
        )
    }

    fun reloadProfile() {
        _uiState.value = loadFromStorage()
    }

    fun refreshProfileFromNetwork() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRefreshingProfile = true)
            repository.refreshProfile()
            _uiState.value = loadFromStorage().copy(isRefreshingProfile = false)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        sessionStorage.setThemeMode(mode.id)
        _uiState.value = _uiState.value.copy(themeMode = mode)
    }

    fun setAccentPalette(palette: AccentPalette) {
        sessionStorage.setAccentId(palette.id)
        _uiState.value = _uiState.value.copy(accentPalette = palette)
    }

    fun setMarkStyle(style: MarkStyle) {
        sessionStorage.setMarkStyleId(style.id)
        _uiState.value = _uiState.value.copy(markStyle = style)
    }

    fun setPowerSavingMode(enabled: Boolean, context: Context) {
        sessionStorage.setPowerSavingEnabled(enabled)
        _uiState.value = _uiState.value.copy(powerSavingMode = enabled)
        if (sessionStorage.isLoggedIn() && sessionStorage.isAutoSyncEnabled()) {
            DiarySyncWorker.schedulePeriodicSync(context, sessionStorage.getSyncIntervalMinutes().toLong())
        }
    }

    fun setLanguageCode(code: String) {
        sessionStorage.setLanguageCode(code)
        _uiState.value = _uiState.value.copy(languageCode = code)
    }

    fun setAutoSyncEnabled(enabled: Boolean, context: Context) {
        sessionStorage.setAutoSyncEnabled(enabled)
        _uiState.value = _uiState.value.copy(autoSyncEnabled = enabled)
        if (enabled) {
            DiarySyncWorker.schedulePeriodicSync(context, sessionStorage.getSyncIntervalMinutes().toLong())
        } else {
            DiarySyncWorker.cancelPeriodicSync(context)
        }
    }
}

// ---------------- AUTH ----------------
data class AuthUiState(
    val isLoggedIn: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val studentName: String? = null,
    val schoolName: String? = null,
    val className: String? = null,
    val showCaptchaDialog: Boolean = false,
    val captchaUrl: String? = null
)

class AuthViewModel(
    private val repository: SchoolsByRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(
            isLoggedIn = repository.isUserLoggedIn(),
            studentName = repository.getStudentName(),
            schoolName = repository.getSchoolName(),
            className = repository.getClassName()
        )
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun login(username: String, pass: String, emptyFieldsMessage: String = "Введите логин и пароль") {
        if (username.isBlank() || pass.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = emptyFieldsMessage)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val result = repository.login(username, pass)
            if (result.isSuccess) {
                val data = result.getOrThrow()
                _uiState.value = AuthUiState(
                    isLoggedIn = true,
                    isLoading = false,
                    studentName = data.pupilName,
                    schoolName = data.schoolName,
                    className = data.className
                )
                runCatching { DiarySyncWorker.schedulePeriodicSync(SchoolByApplication.instance) }
                runCatching { repository.syncNews() }
            } else {
                val err = result.exceptionOrNull()?.message ?: "Ошибка входа"
                val isCaptcha = err.contains("капч", ignoreCase = true)
                val sub = repository.getSubdomain() ?: "schools"
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err,
                    showCaptchaDialog = isCaptcha,
                    captchaUrl = if (isCaptcha) "https://$sub.schools.by/captcha/" else null
                )
            }
        }
    }

    fun onCaptchaSolved() {
        _uiState.value = _uiState.value.copy(showCaptchaDialog = false, errorMessage = null)
    }

    fun dismissCaptcha() {
        _uiState.value = _uiState.value.copy(showCaptchaDialog = false)
    }

    fun logout() {
        repository.logout()
        _uiState.value = AuthUiState(isLoggedIn = false)
    }
}

// ---------------- HOME (TODAY DASHBOARD) ----------------
data class HomeUiState(
    val studentName: String? = null,
    val className: String? = null,
    val schoolName: String? = null,
    val todayDay: DayWithLessons? = null,
    val tomorrowDay: DayWithLessons? = null,
    val quarterMarksFeed: List<QuarterMarkFeedItem> = emptyList(),
    val gpaTrend: List<GpaTrendPoint> = emptyList(),
    val unseenNewMarksCount: Int = 0,
    val overallAverage: Double = 0.0,
    val atRiskSubjects: List<SubjectSummary> = emptyList(),
    val calendarStatus: BelarusSchoolCalendar.SchoolCalendarStatus = BelarusSchoolCalendar.getStatus(),
    val completedHomeworkKeys: Set<String> = emptySet(),
    val lastSyncTimestamp: Long = 0L,
    val isSyncing: Boolean = false,
    val syncError: String? = null
)

class HomeViewModel(
    private val repository: SchoolsByRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeUiState(
            studentName = repository.getStudentName(),
            className = repository.getClassName(),
            schoolName = repository.getSchoolName(),
            calendarStatus = BelarusSchoolCalendar.getStatus(className = repository.getClassName()),
            completedHomeworkKeys = repository.getCompletedHomeworkKeys(),
            lastSyncTimestamp = repository.getLastSyncTimestamp()
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var activeQuarterId: String? = null
    private var daysJob: Job? = null
    private var summariesJob: Job? = null

    init {
        observeQuarters()
        refresh(force = false)
    }

    private fun observeQuarters() {
        repository.getQuarters().onEach { quarters ->
            val current = quarters.find { it.isCurrent }?.id ?: quarters.firstOrNull()?.id ?: return@onEach
            if (current != activeQuarterId) {
                activeQuarterId = current
                observeQuarterDays(current)
                observeQuarterSummaries(current)
            }
        }.launchIn(viewModelScope)
    }

    private fun observeQuarterDays(quarterId: String) {
        daysJob?.cancel()
        daysJob = repository.getAllDaysWithLessons(quarterId).onEach { allDays ->
            val currentSnapshot = _uiState.value
            val updated = withContext(Dispatchers.Default) {
                computeDaySections(currentSnapshot, allDays)
            }
            _uiState.value = updated
        }.launchIn(viewModelScope)
    }

    private fun computeDaySections(
        current: HomeUiState,
        allDays: List<DayWithLessons>
    ): HomeUiState {
        val today = LocalDate.now()
        val parsedPairs = allDays.map { day ->
            val date = day.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            day to date
        }

        val todayDay = parsedPairs.firstOrNull { it.second == today }?.first
        val tomorrowDay = parsedPairs
            .filter { (day, date) ->
                date != null && date.isAfter(today) && day.lessons.isNotEmpty()
            }
            .minByOrNull { it.second!! }
            ?.first

        val unseenKeys = repository.getUnseenNewMarkKeys()
        val feedItems = mutableListOf<QuarterMarkFeedItem>()

        parsedPairs
            .sortedWith(compareByDescending<Pair<DayWithLessons, LocalDate?>> { it.second ?: LocalDate.MIN })
            .forEach { (day, _) ->
                day.lessons.forEachIndexed { lessonIdx, lesson ->
                    val numeric = lesson.numericGrades
                    if (numeric.isNotEmpty()) {
                        val markToken = lesson.mark ?: numeric.joinToString("/")
                        val key = "${day.dayId}_${lessonIdx}_${lesson.number}_${lesson.subject}_$markToken"
                        feedItems.add(
                            QuarterMarkFeedItem(
                                key = key,
                                subject = lesson.subject,
                                markDisplay = markToken,
                                numericGrades = numeric,
                                dayLabel = day.label,
                                dateIso = day.dateIso,
                                isNew = unseenKeys.contains(key)
                            )
                        )
                    }
                }
            }

        val trend = buildQuarterGpaTrend(allDays)

        return current.copy(
            studentName = repository.getStudentName(),
            className = repository.getClassName(),
            schoolName = repository.getSchoolName(),
            todayDay = todayDay,
            tomorrowDay = tomorrowDay,
            quarterMarksFeed = feedItems,
            gpaTrend = trend,
            unseenNewMarksCount = feedItems.count { it.isNew },
            calendarStatus = BelarusSchoolCalendar.getStatus(today = today, className = repository.getClassName()),
            completedHomeworkKeys = repository.getCompletedHomeworkKeys(),
            lastSyncTimestamp = repository.getLastSyncTimestamp()
        )
    }

    private fun observeQuarterSummaries(quarterId: String) {
        summariesJob?.cancel()
        summariesJob = repository.getSubjectSummaries(quarterId).onEach { summaries ->
            val nonZero = summaries.filter { it.averageGrade > 0.0 }
            val overall = if (nonZero.isNotEmpty()) nonZero.map { it.averageGrade }.average() else 0.0
            val atRisk = summaries.filter { !it.isAttested && it.grades.isNotEmpty() }
            _uiState.value = _uiState.value.copy(
                overallAverage = overall,
                atRiskSubjects = atRisk,
                calendarStatus = BelarusSchoolCalendar.getStatus(className = repository.getClassName())
            )
        }.launchIn(viewModelScope)
    }

    fun refresh(force: Boolean = true) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSyncing = true, syncError = null)
            if (repository.getClassName().isNullOrBlank()) {
                repository.refreshProfile()
            }
            val result = repository.syncDiary(force = force)
            _uiState.value = _uiState.value.copy(
                isSyncing = false,
                syncError = result.exceptionOrNull()?.message,
                studentName = repository.getStudentName(),
                className = repository.getClassName(),
                schoolName = repository.getSchoolName(),
                calendarStatus = BelarusSchoolCalendar.getStatus(className = repository.getClassName()),
                lastSyncTimestamp = repository.getLastSyncTimestamp()
            )
        }
    }

    fun toggleHomeworkCompleted(lessonKey: String) {
        val current = repository.getCompletedHomeworkKeys()
        val updated = repository.setHomeworkCompleted(lessonKey, !current.contains(lessonKey))
        _uiState.value = _uiState.value.copy(completedHomeworkKeys = updated)
    }

    fun markAllMarksSeen() {
        repository.markAllMarksSeen()
        val updatedFeed = _uiState.value.quarterMarksFeed.map { it.copy(isNew = false) }
        _uiState.value = _uiState.value.copy(
            quarterMarksFeed = updatedFeed,
            unseenNewMarksCount = 0
        )
    }

    fun markSingleMarkSeen(key: String) {
        repository.markSingleMarkSeen(key)
        val updatedFeed = _uiState.value.quarterMarksFeed.map {
            if (it.key == key) it.copy(isNew = false) else it
        }
        _uiState.value = _uiState.value.copy(
            quarterMarksFeed = updatedFeed,
            unseenNewMarksCount = updatedFeed.count { it.isNew }
        )
    }
}

// ---------------- DIARY (WEEK VIEW) ----------------
data class DiaryUiState(
    val quarters: List<QuarterTab> = emptyList(),
    val selectedQuarterId: String? = null,
    val days: List<DayWithLessons> = emptyList(),
    val upcomingTests: List<Lesson> = emptyList(),
    val completedHomeworkKeys: Set<String> = emptySet(),
    val isSyncing: Boolean = false,
    val syncError: String? = null,
    val showCaptchaDialog: Boolean = false,
    val captchaUrl: String? = null,
    val prevWeekDate: LocalDate? = null,
    val nextWeekDate: LocalDate? = null,
    val currentWeekDate: LocalDate? = null,
    val currentWeekKey: String? = null,
    val missedLessons: Int? = null,
    val missedUnexcused: Int? = null,
    val isSigned: Boolean = false,
    val hasWeekMetadata: Boolean = false,
    val canPrevWeek: Boolean = false,
    val canNextWeek: Boolean = false,
    val isOnCurrentQuarterAndWeek: Boolean = true,
    val weekTransitionDirection: Int = 0
)

class DiaryViewModel(
    private val repository: SchoolsByRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DiaryUiState(completedHomeworkKeys = repository.getCompletedHomeworkKeys())
    )
    val uiState: StateFlow<DiaryUiState> = _uiState.asStateFlow()

    private var quarterDataJob: Job? = null
    private var syncJob: Job? = null
    private var activeSyncTarget: Pair<String?, LocalDate?>? = null
    private var userSelectedQuarterExplicitly = false
    private var explicitWeekNavigation = false

    init {
        observeQuarters()
        observeCurrentWeek()
        sync(force = false)
    }

    private fun resolveCurrentQuarterId(quarters: List<QuarterTab>): String? {
        quarters.find { it.isCurrent }?.id?.let { return it }
        val cal = BelarusSchoolCalendar.getStatus(className = repository.getClassName())
        val calQuarter = cal.quarterNumber ?: cal.nextQuarterNumber ?: 1
        return quarters.getOrNull(calQuarter - 1)?.id ?: quarters.firstOrNull()?.id
    }

    private fun resolveQuarterNumber(quarters: List<QuarterTab>, quarterId: String?): Int? {
        if (quarterId == null) {
            val idx = quarters.indexOfFirst { it.isCurrent }
            if (idx in 0..3) return idx + 1
            return BelarusSchoolCalendar.getStatus(className = repository.getClassName()).quarterNumber
        }
        val idx = quarters.indexOfFirst { it.id == quarterId }
        if (idx in 0..3) return idx + 1
        return quarterId.toIntOrNull()?.takeIf { it in 1..4 }
    }

    private fun displayedMonday(state: DiaryUiState): LocalDate? {
        val firstDayDate = state.days.firstOrNull()?.dateIso?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        }
        return (state.currentWeekDate ?: firstDayDate)
            ?.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }

    private fun computePrevWeekCandidate(state: DiaryUiState): LocalDate? {
        val monday = displayedMonday(state)
        val rawCandidate = when {
            state.hasWeekMetadata -> state.prevWeekDate
            monday != null -> monday.minusWeeks(1)
            else -> null
        } ?: return null

        val quarterNum = resolveQuarterNumber(state.quarters, state.selectedQuarterId)
        val gradeLevel = BelarusSchoolCalendar.extractGradeLevel(repository.getClassName())
        val referenceDate = monday ?: LocalDate.now()
        return if (quarterNum != null &&
            !BelarusSchoolCalendar.doesWeekOverlapQuarter(rawCandidate, quarterNum, referenceDate, gradeLevel)
        ) {
            null
        } else {
            rawCandidate
        }
    }

    private fun computeNextWeekCandidate(state: DiaryUiState): LocalDate? {
        val monday = displayedMonday(state)
        val rawCandidate = when {
            state.hasWeekMetadata -> state.nextWeekDate
            monday != null -> monday.plusWeeks(1)
            else -> null
        } ?: return null

        val quarterNum = resolveQuarterNumber(state.quarters, state.selectedQuarterId)
        val gradeLevel = BelarusSchoolCalendar.extractGradeLevel(repository.getClassName())
        val referenceDate = monday ?: LocalDate.now()
        return if (quarterNum != null &&
            !BelarusSchoolCalendar.doesWeekOverlapQuarter(rawCandidate, quarterNum, referenceDate, gradeLevel)
        ) {
            null
        } else {
            rawCandidate
        }
    }

    private fun updateState(transform: (DiaryUiState) -> DiaryUiState) {
        val next = transform(_uiState.value)
        val currentQuarterId = resolveCurrentQuarterId(next.quarters)
        val isCurrentQuarter = currentQuarterId == null ||
            next.selectedQuarterId == null ||
            next.selectedQuarterId == currentQuarterId
        val monday = displayedMonday(next)
        val todayMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val isOnCurrent = isCurrentQuarter &&
            (!explicitWeekNavigation || monday == null || monday == todayMonday)
        val canPrev = computePrevWeekCandidate(next) != null
        val canNext = computeNextWeekCandidate(next) != null
        _uiState.value = next.copy(
            canPrevWeek = canPrev,
            canNextWeek = canNext,
            isOnCurrentQuarterAndWeek = isOnCurrent
        )
    }

    private fun observeQuarters() {
        repository.getQuarters().onEach { quarters ->
            val current = resolveCurrentQuarterId(quarters)
            val selected = if (userSelectedQuarterExplicitly &&
                _uiState.value.selectedQuarterId != null &&
                quarters.any { it.id == _uiState.value.selectedQuarterId }
            ) {
                _uiState.value.selectedQuarterId
            } else {
                current
            }
            updateState {
                it.copy(
                    quarters = quarters,
                    selectedQuarterId = selected
                )
            }
            if (quarterDataJob == null && selected != null) {
                observeQuarterData(selected)
            }
        }.launchIn(viewModelScope)
    }

    private fun observeCurrentWeek() {
        repository.currentWeek.onEach { week ->
            if (week != null) {
                val weekKey = week.weekDate?.toString()
                    ?: Regex("\\d{4}-\\d{2}-\\d{2}").find(week.weekId.orEmpty())?.value
                    ?: _uiState.value.currentWeekDate?.toString()
                    ?: "week_current"
                updateState {
                    it.copy(
                        prevWeekDate = week.prevWeekDate,
                        nextWeekDate = week.nextWeekDate,
                        currentWeekKey = weekKey,
                        currentWeekDate = week.weekDate ?: it.currentWeekDate,
                        missedLessons = week.missedLessons,
                        missedUnexcused = week.missedUnexcused,
                        isSigned = week.isSigned,
                        hasWeekMetadata = true
                    )
                }
                _uiState.value.selectedQuarterId?.let { qId ->
                    observeQuarterData(qId, weekKey)
                }
            }
        }.launchIn(viewModelScope)
    }

    fun selectQuarter(quarterId: String) {
        userSelectedQuarterExplicitly = true
        explicitWeekNavigation = false
        quarterDataJob?.cancel()
        updateState {
            it.copy(
                selectedQuarterId = quarterId,
                currentWeekDate = null,
                currentWeekKey = null,
                syncError = null,
                prevWeekDate = null,
                nextWeekDate = null,
                missedLessons = null,
                missedUnexcused = null,
                isSigned = false,
                hasWeekMetadata = false,
                weekTransitionDirection = 0
            )
        }
        observeQuarterData(quarterId, null)
        sync(quarterId = quarterId, weekDate = null, force = false)
    }

    private fun observeQuarterData(quarterId: String, weekKey: String? = _uiState.value.currentWeekKey) {
        quarterDataJob?.cancel()
        quarterDataJob = repository.getDaysWithLessons(quarterId, weekKey).onEach { days ->
            val (upcoming, completed) = withContext(Dispatchers.Default) {
                val tests = days.flatMap { day ->
                    day.lessons.filter { it.looksLikeUpcomingTest && it.numericGrades.isEmpty() && !it.isAbsent }
                }
                tests to repository.getCompletedHomeworkKeys()
            }
            updateState {
                it.copy(
                    days = days,
                    upcomingTests = upcoming,
                    completedHomeworkKeys = completed
                )
            }
        }.launchIn(viewModelScope)
    }

    fun toggleHomeworkCompleted(lessonKey: String) {
        val current = repository.getCompletedHomeworkKeys()
        val updated = repository.setHomeworkCompleted(lessonKey, !current.contains(lessonKey))
        updateState { it.copy(completedHomeworkKeys = updated) }
    }

    fun sync(
        quarterId: String? = null,
        weekDate: LocalDate? = _uiState.value.currentWeekDate,
        force: Boolean = false
    ) {
        val targetQuarterId = quarterId ?: _uiState.value.selectedQuarterId
        val target = targetQuarterId to weekDate
        if (_uiState.value.isSyncing && !force && activeSyncTarget == target) return
        syncJob?.cancel()
        activeSyncTarget = target
        syncJob = viewModelScope.launch {
            updateState {
                it.copy(
                    isSyncing = true,
                    syncError = null,
                    currentWeekDate = weekDate,
                    selectedQuarterId = targetQuarterId
                )
            }
            val result = repository.syncDiary(quarterId = targetQuarterId, force = force, weekDate = weekDate)
            if (coroutineContext[Job]?.isActive == false) return@launch
            if (result.isFailure) {
                val err = result.exceptionOrNull()?.message.orEmpty().ifBlank { "Ошибка загрузки" }
                val isCaptcha = err.contains("капч", ignoreCase = true)
                val sub = repository.getSubdomain() ?: "schools"
                updateState {
                    it.copy(
                        isSyncing = false,
                        syncError = err,
                        showCaptchaDialog = isCaptcha,
                        captchaUrl = if (isCaptcha) "https://$sub.schools.by/captcha/" else null
                    )
                }
            } else {
                updateState {
                    it.copy(
                        isSyncing = false,
                        syncError = null,
                        showCaptchaDialog = false
                    )
                }
            }
            activeSyncTarget = null
        }
    }

    fun loadPrevWeek() {
        val state = _uiState.value
        val date = computePrevWeekCandidate(state) ?: return
        val key = date.toString()
        explicitWeekNavigation = true
        updateState {
            it.copy(
                currentWeekDate = date,
                currentWeekKey = key,
                weekTransitionDirection = -1
            )
        }
        _uiState.value.selectedQuarterId?.let { qId -> observeQuarterData(qId, key) }
        sync(quarterId = _uiState.value.selectedQuarterId, weekDate = date)
    }

    fun loadNextWeek() {
        val state = _uiState.value
        val date = computeNextWeekCandidate(state) ?: return
        val key = date.toString()
        explicitWeekNavigation = true
        updateState {
            it.copy(
                currentWeekDate = date,
                currentWeekKey = key,
                weekTransitionDirection = 1
            )
        }
        _uiState.value.selectedQuarterId?.let { qId -> observeQuarterData(qId, key) }
        sync(quarterId = _uiState.value.selectedQuarterId, weekDate = date)
    }

    fun loadCurrentWeek() {
        val currentQuarterId = resolveCurrentQuarterId(_uiState.value.quarters)
        userSelectedQuarterExplicitly = false
        explicitWeekNavigation = false
        updateState {
            it.copy(
                selectedQuarterId = currentQuarterId,
                currentWeekDate = null,
                currentWeekKey = null,
                syncError = null,
                prevWeekDate = null,
                nextWeekDate = null,
                hasWeekMetadata = false,
                weekTransitionDirection = 0
            )
        }
        if (currentQuarterId != null) {
            observeQuarterData(currentQuarterId, null)
        }
        sync(quarterId = currentQuarterId, weekDate = null, force = true)
    }

    fun onCaptchaSolved() {
        updateState { it.copy(showCaptchaDialog = false, syncError = null) }
        sync(quarterId = _uiState.value.selectedQuarterId, weekDate = _uiState.value.currentWeekDate)
    }

    fun dismissCaptcha() {
        updateState { it.copy(showCaptchaDialog = false) }
    }
}

// ---------------- ANALYTICS & REPORT CARD ----------------
enum class SubjectSortMode {
    ALPHABET,
    GPA_ASC,
    AT_RISK
}

data class AnalyticsUiState(
    val selectedQuarterId: String? = null,
    val quarters: List<QuarterTab> = emptyList(),
    val currentQuarterIndex: Int = 0,
    val summaries: List<SubjectSummary> = emptyList(),
    val currentQuarterSummaries: List<SubjectSummary> = emptyList(),
    val gpaTrend: List<GpaTrendPoint> = emptyList(),
    val overallAverage: Double = 0.0,
    val atRiskSubjects: List<SubjectSummary> = emptyList(),
    val sortMode: SubjectSortMode = SubjectSortMode.ALPHABET,
    val simulationSubject: SubjectSummary? = null,
    val disabledOriginalIndices: Set<Int> = emptySet(),
    val addedSimulatedGrades: List<Int> = emptyList(),
    val simulatedAverage: Double = 0.0,
    val simulatedPredictedMark: Int = 0,
    val simulatedIsAttested: Boolean = false,
    val simulatedMarksNeeded: Int = 3,
    val termMarks: List<TermMarkItem> = emptyList(),
    val isSyncingTermMarks: Boolean = false,
    val isSyncingWeeks: Boolean = false,
    val gradeLevel: Int? = null
)

class AnalyticsViewModel(
    private val repository: SchoolsByRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AnalyticsUiState(
            gradeLevel = BelarusSchoolCalendar.extractGradeLevel(repository.getClassName())
        )
    )
    val uiState: StateFlow<AnalyticsUiState> = _uiState.asStateFlow()

    private var summaryJob: Job? = null
    private var daysTrendJob: Job? = null
    private var currentQuarterJob: Job? = null
    private var observedCurrentQuarterId: String? = null
    private var observedSelectedQuarterId: String? = null
    private var userSelectedQuarterExplicitly = false

    init {
        observeQuarters()
        observeTermMarks()
    }

    private fun observeQuarters() {
        repository.getQuarters().onEach { quarters ->
            val currentIdx = quarters.indexOfFirst { it.isCurrent }.takeIf { it >= 0 } ?: 0
            val currentId = quarters.getOrNull(currentIdx)?.id ?: quarters.firstOrNull()?.id
            val selected = if (userSelectedQuarterExplicitly && _uiState.value.selectedQuarterId != null && quarters.any { it.id == _uiState.value.selectedQuarterId }) {
                _uiState.value.selectedQuarterId
            } else {
                currentId
            }
            _uiState.value = _uiState.value.copy(
                quarters = quarters,
                currentQuarterIndex = currentIdx,
                selectedQuarterId = selected,
                gradeLevel = BelarusSchoolCalendar.extractGradeLevel(repository.getClassName())
            )
            if (currentId != null && currentId != observedCurrentQuarterId) {
                observedCurrentQuarterId = currentId
                observeCurrentQuarterSummaries(currentId)
            }
            if (selected != null && selected != observedSelectedQuarterId) {
                observedSelectedQuarterId = selected
                observeSummaries(selected)
                observeDaysTrend(selected)
            }
        }.launchIn(viewModelScope)
    }

    private fun observeDaysTrend(quarterId: String) {
        daysTrendJob?.cancel()
        daysTrendJob = repository.getAllDaysWithLessons(quarterId).onEach { days ->
            val trend = withContext(Dispatchers.Default) { buildQuarterGpaTrend(days) }
            _uiState.value = _uiState.value.copy(gpaTrend = trend)
        }.launchIn(viewModelScope)
    }

    private fun observeCurrentQuarterSummaries(currentQuarterId: String) {
        currentQuarterJob?.cancel()
        currentQuarterJob = repository.getSubjectSummaries(currentQuarterId).onEach { list ->
            _uiState.value = _uiState.value.copy(
                currentQuarterSummaries = list,
                gradeLevel = BelarusSchoolCalendar.extractGradeLevel(repository.getClassName())
            )
        }.launchIn(viewModelScope)
    }

    private fun observeTermMarks() {
        repository.getTermMarks().onEach { marks ->
            _uiState.value = _uiState.value.copy(termMarks = marks)
        }.launchIn(viewModelScope)
        syncTermMarks()
    }

    fun syncTermMarks() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSyncingTermMarks = true)
            repository.syncTermMarks()
            _uiState.value = _uiState.value.copy(
                isSyncingTermMarks = false,
                gradeLevel = BelarusSchoolCalendar.extractGradeLevel(repository.getClassName())
            )
        }
    }

    fun syncAllWeeks() {
        val qId = _uiState.value.selectedQuarterId ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSyncingWeeks = true)
            repository.syncAllWeeksForQuarter(qId)
            _uiState.value = _uiState.value.copy(isSyncingWeeks = false)
        }
    }

    fun setSortMode(mode: SubjectSortMode) {
        _uiState.value = _uiState.value.copy(sortMode = mode)
    }

    fun selectQuarter(quarterId: String) {
        userSelectedQuarterExplicitly = true
        observedSelectedQuarterId = quarterId
        _uiState.value = _uiState.value.copy(selectedQuarterId = quarterId)
        observeSummaries(quarterId)
        observeDaysTrend(quarterId)
    }

    private fun observeSummaries(quarterId: String) {
        summaryJob?.cancel()
        summaryJob = repository.getSubjectSummaries(quarterId).onEach { rawList ->
            val currentTermMarks = _uiState.value.termMarks
            val currentQuarters = _uiState.value.quarters
            val (list, overall, atRisk) = withContext(Dispatchers.Default) {
                val resolved = if (rawList.isNotEmpty()) {
                    rawList
                } else {
                    computeSummariesFromTermMarks(quarterId, currentTermMarks, currentQuarters)
                }
                val nonZero = resolved.filter { it.averageGrade > 0.0 }
                val avg = if (nonZero.isNotEmpty()) nonZero.map { it.averageGrade }.average() else 0.0
                val risk = resolved.filter { !it.isAttested && it.grades.isNotEmpty() }
                Triple(resolved, avg, risk)
            }
            _uiState.value = _uiState.value.copy(
                summaries = list,
                overallAverage = overall,
                atRiskSubjects = atRisk
            )
        }.launchIn(viewModelScope)
    }

    private fun computeSummariesFromTermMarks(
        quarterId: String,
        termMarks: List<TermMarkItem>,
        quarters: List<QuarterTab>
    ): List<SubjectSummary> {
        if (termMarks.isEmpty()) return emptyList()
        val qIndex = quarters.indexOfFirst { it.id == quarterId }.takeIf { it >= 0 }
            ?: (quarterId.toIntOrNull()?.minus(1) ?: 0)

        return termMarks.mapNotNull { item ->
            val markStr = when (qIndex) {
                0 -> item.quarter1
                1 -> item.quarter2
                2 -> item.quarter3
                3 -> item.quarter4
                else -> null
            }
            val mark = markStr?.toIntOrNull() ?: return@mapNotNull null
            SubjectSummary(
                subject = item.subject,
                grades = listOf(mark),
                rawMarks = listOf(markStr),
                averageGrade = mark.toDouble(),
                predictedGrade = mark,
                isAttested = true,
                marksNeededForAttestation = 0
            )
        }
    }

    // ---- Interactive Simulator (Add & Toggle/Remove Existing Marks) ----
    fun startSimulation(subject: SubjectSummary) {
        val original = GradeForecastCalculator.expandMarks(subject.grades)
        val forecast = GradeForecastCalculator.predict(original)
        _uiState.value = _uiState.value.copy(
            simulationSubject = subject.copy(grades = original),
            disabledOriginalIndices = emptySet(),
            addedSimulatedGrades = emptyList(),
            simulatedAverage = forecast?.average ?: subject.averageGrade,
            simulatedPredictedMark = forecast?.roundedMark ?: subject.predictedGrade,
            simulatedIsAttested = forecast?.isAttested ?: subject.isAttested,
            simulatedMarksNeeded = forecast?.marksNeededForAttestation ?: subject.marksNeededForAttestation
        )
    }

    fun toggleOriginalGrade(index: Int) {
        val subject = _uiState.value.simulationSubject ?: return
        val currentDisabled = _uiState.value.disabledOriginalIndices.toMutableSet()
        if (currentDisabled.contains(index)) {
            currentDisabled.remove(index)
        } else {
            currentDisabled.add(index)
        }
        recomputeSimulation(subject.grades, currentDisabled, _uiState.value.addedSimulatedGrades)
    }

    fun addSimulatedGrade(grade: Int) {
        val subject = _uiState.value.simulationSubject ?: return
        val newAdded = _uiState.value.addedSimulatedGrades + grade
        recomputeSimulation(subject.grades, _uiState.value.disabledOriginalIndices, newAdded)
    }

    fun addSimulatedDoubleGrade(first: Int, second: Int) {
        val subject = _uiState.value.simulationSubject ?: return
        val newAdded = _uiState.value.addedSimulatedGrades + listOf(first, second)
        recomputeSimulation(subject.grades, _uiState.value.disabledOriginalIndices, newAdded)
    }

    fun removeAddedSimulatedGrade(addedIndex: Int) {
        val subject = _uiState.value.simulationSubject ?: return
        val currentAdded = _uiState.value.addedSimulatedGrades.toMutableList()
        if (addedIndex in currentAdded.indices) {
            currentAdded.removeAt(addedIndex)
            recomputeSimulation(subject.grades, _uiState.value.disabledOriginalIndices, currentAdded)
        }
    }

    fun applyGoalMarks(targetMark: Int, gradeToUse: Int = 10) {
        val subject = _uiState.value.simulationSubject ?: return
        val active = subject.grades.filterIndexed { i, _ -> !_uiState.value.disabledOriginalIndices.contains(i) } +
            _uiState.value.addedSimulatedGrades
        val advice = GradeForecastCalculator.calculateRequiredMarks(active, targetMark, gradeToUse) ?: return
        if (advice.marksCountNeeded > 0) {
            val extra = List(advice.marksCountNeeded) { gradeToUse }
            recomputeSimulation(
                subject.grades,
                _uiState.value.disabledOriginalIndices,
                _uiState.value.addedSimulatedGrades + extra
            )
        }
    }

    private fun recomputeSimulation(
        original: List<Int>,
        disabledIndices: Set<Int>,
        added: List<Int>
    ) {
        val forecast = GradeForecastCalculator.calculateSimulation(original, disabledIndices, added)
        _uiState.value = _uiState.value.copy(
            disabledOriginalIndices = disabledIndices,
            addedSimulatedGrades = added,
            simulatedAverage = forecast?.average ?: 0.0,
            simulatedPredictedMark = forecast?.roundedMark ?: 0,
            simulatedIsAttested = forecast?.isAttested ?: false,
            simulatedMarksNeeded = forecast?.marksNeededForAttestation ?: GradeForecastCalculator.MIN_MARKS_FOR_ATTESTATION
        )
    }

    fun resetSimulation() {
        val subject = _uiState.value.simulationSubject ?: return
        startSimulation(subject)
    }

    fun closeSimulation() {
        _uiState.value = _uiState.value.copy(simulationSubject = null)
    }
}

// ---------------- NEWS ----------------
class NewsViewModel(private val repository: SchoolsByRepository) : ViewModel() {
    private val _news = MutableStateFlow<List<NewsItem>>(emptyList())
    val news: StateFlow<List<NewsItem>> = _news.asStateFlow()

    init {
        repository.getNews().onEach {
            _news.value = it
            if (it.isEmpty()) refresh()
        }.launchIn(viewModelScope)
    }

    fun refresh() {
        viewModelScope.launch { repository.syncNews() }
    }
}

internal fun buildQuarterGpaTrend(allDays: List<DayWithLessons>): List<GpaTrendPoint> {
    val formatter = DateTimeFormatter.ofPattern("dd.MM")
    val sorted = allDays
        .map { day ->
            val date = day.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            day to date
        }
        .groupBy { (day, date) -> date?.toString() ?: day.dayId }
        .values
        .map { sameDateEntries ->
            sameDateEntries.maxByOrNull { (d, _) -> d.lessons.sumOf { it.numericGrades.size } }
                ?: sameDateEntries.first()
        }
        .sortedWith(compareBy<Pair<DayWithLessons, LocalDate?>> { it.second ?: LocalDate.MAX }.thenBy { it.first.dayId })

    var runningSum = 0
    var runningCount = 0
    val points = mutableListOf<GpaTrendPoint>()

    sorted.forEach { (day, date) ->
        val dayGrades = day.lessons.flatMap { it.numericGrades }
        if (dayGrades.isNotEmpty()) {
            runningSum += dayGrades.sum()
            runningCount += dayGrades.size
            val dayMarksSummary = day.lessons
                .filter { it.numericGrades.isNotEmpty() }
                .joinToString(", ") { it.mark ?: it.numericGrades.joinToString("/") }
                .ifBlank { dayGrades.joinToString(", ") }
            val label = date?.format(formatter) ?: day.label?.take(8).orEmpty()
            points.add(
                GpaTrendPoint(
                    dateLabel = label,
                    average = runningSum.toDouble() / runningCount,
                    lastMark = dayMarksSummary,
                    marksCount = runningCount
                )
            )
        }
    }
    return points
}
