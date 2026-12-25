package by.schoolbypro.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import by.schoolbypro.data.model.AppError
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.data.network.CaptchaRequiredException
import by.schoolbypro.data.network.SchoolsByRemoteDataSourceImpl
import by.schoolbypro.data.network.SessionExpiredException
import by.schoolbypro.data.repository.SchoolsByRepository
import by.schoolbypro.data.security.LANGUAGE_SYSTEM
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.domain.BelarusSchoolCalendar
import by.schoolbypro.domain.NonGradedSubjects
import by.schoolbypro.domain.model.DayWithLessons
import by.schoolbypro.domain.model.GpaTrendPoint
import by.schoolbypro.domain.model.NewMarkKeyBuilder
import by.schoolbypro.domain.model.QuarterMarkFeedItem
import by.schoolbypro.domain.model.SubjectSummary
import by.schoolbypro.forecast.GradeForecastCalculator
import by.schoolbypro.ui.theme.AccentPalette
import by.schoolbypro.ui.theme.MarkStyle
import by.schoolbypro.ui.theme.ThemeMode
import by.schoolbypro.worker.DiarySyncWorker
import by.schoolbypro.worker.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

// ---------------- SETTINGS & APPEARANCE ----------------
data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.PANTONE_CLASSIC_BLUE,
    val markStyle: MarkStyle = MarkStyle.GLASS_SQUIRCLE,
    val powerSavingMode: Boolean = false,
    val reduceTransparency: Boolean = false,
    val increaseContrast: Boolean = false,
    val glassClarity: Float = 0.5f,
    val languageCode: String = LANGUAGE_SYSTEM,
    val autoSyncEnabled: Boolean = true,
    val syncIntervalMinutes: Int = 30,
    val hasSecureStorageError: Boolean = false,
    val pupilName: String? = null,
    val schoolName: String? = null,
    val className: String? = null,
    val pupilId: String? = null,
    val subdomain: String? = null,
    val isRefreshingProfile: Boolean = false,
    val isDemoMode: Boolean = false,
    val profileErrorRes: Int? = null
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
            reduceTransparency = sessionStorage.isReduceTransparencyEnabled(),
            increaseContrast = sessionStorage.isIncreaseContrastEnabled(),
            glassClarity = sessionStorage.getGlassClarity(),
            languageCode = sessionStorage.getLanguageCode(),
            autoSyncEnabled = sessionStorage.isAutoSyncEnabled(),
            syncIntervalMinutes = sessionStorage.getSyncIntervalMinutes(),
            hasSecureStorageError = sessionStorage.hasSecureStorageError(),
            pupilName = sessionStorage.getPupilName(),
            schoolName = sessionStorage.getSchoolName(),
            className = sessionStorage.getClassName(),
            pupilId = sessionStorage.getPupilId(),
            subdomain = sessionStorage.getSubdomain(),
            isDemoMode = sessionStorage.isDemoMode()
        )
    }

    fun reloadProfile() {
        _uiState.value = loadFromStorage()
    }

    fun refreshProfileFromNetwork() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRefreshingProfile = true, profileErrorRes = null)
            val result = captureResult { repository.refreshProfile() }
            _uiState.value = loadFromStorage().copy(
                isRefreshingProfile = false,
                profileErrorRes = result.exceptionOrNull()?.toAppError()?.messageRes
            )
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

    fun setReduceTransparency(enabled: Boolean) {
        sessionStorage.setReduceTransparency(enabled)
        _uiState.value = _uiState.value.copy(reduceTransparency = enabled)
    }

    fun setIncreaseContrast(enabled: Boolean) {
        sessionStorage.setIncreaseContrast(enabled)
        _uiState.value = _uiState.value.copy(increaseContrast = enabled)
    }

    fun setGlassClarity(value: Float) {
        val normalized = value.coerceIn(0f, 1f)
        sessionStorage.setGlassClarity(normalized)
        _uiState.value = _uiState.value.copy(glassClarity = normalized)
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

    fun setSyncIntervalMinutes(minutes: Int, context: Context) {
        val normalized = minutes.coerceAtLeast(15)
        sessionStorage.setSyncIntervalMinutes(normalized)
        _uiState.value = _uiState.value.copy(syncIntervalMinutes = normalized)
        if (sessionStorage.isLoggedIn() && sessionStorage.isAutoSyncEnabled()) {
            DiarySyncWorker.schedulePeriodicSync(context, normalized.toLong())
        }
    }
}

// ---------------- AUTH ----------------
data class AuthUiState(
    val isLoggedIn: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val errorRes: Int? = null,
    val studentName: String? = null,
    val schoolName: String? = null,
    val className: String? = null,
    val showCaptchaDialog: Boolean = false,
    val captchaUrl: String? = null,
    val isDemoMode: Boolean = false
)

class AuthViewModel(
    private val repository: SchoolsByRepository,
    private val appContext: Context,
    private val onScheduleSync: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(
            isLoggedIn = repository.isUserLoggedIn(),
            studentName = repository.getStudentName(),
            schoolName = repository.getSchoolName(),
            className = repository.getClassName(),
            isDemoMode = repository.isDemoMode()
        )
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    // In-memory only for silent auto-retry after emergency captcha completion
    private var pendingUsername: String? = null
    private var pendingPassword: String? = null

    fun login(username: String, pass: String, emptyFieldsMessage: String = "") {
        if (username.isBlank() || pass.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = emptyFieldsMessage, errorRes = null)
            return
        }
        pendingUsername = username
        pendingPassword = pass
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, errorRes = null)
            val result = captureResult { repository.login(username, pass) }
            if (result.isSuccess) {
                pendingUsername = null
                pendingPassword = null
                val data = result.getOrThrow()
                _uiState.value = AuthUiState(
                    isLoggedIn = true,
                    isLoading = false,
                    studentName = data.pupilName,
                    schoolName = data.schoolName,
                    className = data.className,
                    isDemoMode = false
                )
                runCatching { onScheduleSync() }
                runCatching { repository.syncNews() }
            } else {
                val ex = result.exceptionOrNull()
                val isCaptcha = ex is CaptchaRequiredException
                val captchaUrl = if (isCaptcha) {
                    (ex as? CaptchaRequiredException)?.captchaUrl
                        ?: SchoolsByRemoteDataSourceImpl.resolveCaptchaUrl(repository.getSubdomain())
                } else {
                    pendingUsername = null
                    pendingPassword = null
                    null
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = null,
                    errorRes = ex?.toAppError()?.messageRes,
                    showCaptchaDialog = isCaptcha && captchaUrl != null,
                    captchaUrl = captchaUrl
                )
            }
        }
    }

    fun enterDemoMode() {
        pendingUsername = null
        pendingPassword = null
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val result = captureResult { repository.enterDemoMode() }
            if (result.isSuccess) {
                val data = result.getOrThrow()
                _uiState.value = AuthUiState(
                    isLoggedIn = true,
                    isLoading = false,
                    studentName = data.pupilName,
                    schoolName = data.schoolName,
                    className = data.className,
                    isDemoMode = true
                )
                runCatching { repository.syncNews() }
                runCatching { repository.syncTermMarks() }
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = null,
                    errorRes = AppError.DEMO_FAILED.messageRes
                )
            }
        }
    }

    fun onCaptchaSolved(verifiedUrl: String? = null) {
        _uiState.value = _uiState.value.copy(
            showCaptchaDialog = false,
            captchaUrl = null,
            errorMessage = null,
            errorRes = null
        )
        val user = pendingUsername
        val pass = pendingPassword
        if (!user.isNullOrBlank() && !pass.isNullOrBlank()) {
            login(user, pass)
        }
    }

    fun dismissCaptcha() {
        pendingUsername = null
        pendingPassword = null
        _uiState.value = _uiState.value.copy(showCaptchaDialog = false, captchaUrl = null)
    }

    /** The server session ended: ask to sign in again but keep the offline data. */
    fun expireSession() {
        pendingUsername = null
        pendingPassword = null
        repository.expireSession()
        DiarySyncWorker.cancelPeriodicSync(appContext)
        _uiState.value = AuthUiState(isLoggedIn = false, isDemoMode = false)
    }

    fun logout() {
        pendingUsername = null
        pendingPassword = null
        repository.logout()
        // Stop background sync and drop any marks notification that belongs to the
        // account being signed out.
        DiarySyncWorker.cancelPeriodicSync(appContext)
        NotificationHelper.clearMarkNotifications(appContext)
        _uiState.value = AuthUiState(isLoggedIn = false, isDemoMode = false)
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
    val isLoadingQuarter: Boolean = false,
    val unseenNewMarksCount: Int = 0,
    val overallAverage: Double = 0.0,
    val atRiskSubjects: List<SubjectSummary> = emptyList(),
    val calendarStatus: BelarusSchoolCalendar.SchoolCalendarStatus = BelarusSchoolCalendar.getStatus(),
    val completedHomeworkKeys: Set<String> = emptySet(),
    val lastSyncTimestamp: Long = 0L,
    val isSyncing: Boolean = false,
    val isPrefetchingWeeks: Boolean = false,
    val isDemoMode: Boolean = false,
    val syncError: String? = null,
    val syncErrorRes: Int? = null,
    val showCaptchaDialog: Boolean = false,
    val captchaUrl: String? = null,
    val sessionExpired: Boolean = false,
    /**
     * Set when a background/silent sync hit a captcha challenge. The dialog is not opened
     * automatically: cached data stays on screen and the user decides when to verify.
     */
    val verificationNeeded: Boolean = false
)

private data class HomeCombinedInput(
    val allDays: List<DayWithLessons>,
    val dbSummaries: List<SubjectSummary>,
    val unseenKeys: Set<String>,
    val completedKeys: Set<String>
)

/**
 * Applies [compute] to the current value of this flow and publishes the result
 * without ever overwriting a newer state with a stale snapshot.
 *
 * [compute] may suspend (e.g. run on a background dispatcher) while other
 * writers update this flow based on the *fresh* value. A plain
 * `value = compute(snapshot)` assignment would then revert those newer
 * updates — on the home screen that surfaced as a sync indicator stuck on
 * (`isSyncing` restored from the pre-sync snapshot). Instead the result is
 * published with [compareAndSet]; on contention [compute] retry-runs against
 * the newer snapshot, preserving the intervening fields.
 */
internal suspend fun <T> MutableStateFlow<T>.updateWithRecompute(
    compute: suspend (current: T) -> T
) {
    do {
        val snapshot = value
        val updated = compute(snapshot)
    } while (!compareAndSet(snapshot, updated))
}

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
            lastSyncTimestamp = repository.getLastSyncTimestamp(),
            isDemoMode = repository.isDemoMode()
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var activeQuarterId: String? = null
    private var quarterDataJob: Job? = null

    init {
        observeCompletedHomework()
        observePrefetchState()
        observeQuarters()
        // First paint must never be interrupted by a captcha dialog: load whatever is
        // cached and only surface a compact "verify" banner if the portal asks for one.
        refresh(force = false, silent = true)
    }

    private fun observeCompletedHomework() {
        repository.completedHomeworkKeysFlow.onEach { completed ->
            _uiState.value = _uiState.value.copy(completedHomeworkKeys = completed)
        }.launchIn(viewModelScope)
    }

    private fun observePrefetchState() {
        repository.isPrefetchingWeeksFlow.onEach { prefetching ->
            _uiState.value = _uiState.value.copy(
                isPrefetchingWeeks = prefetching,
                isDemoMode = repository.isDemoMode()
            )
        }.launchIn(viewModelScope)
    }

    private fun observeQuarters() {
        repository.getQuarters().onEach { quarters ->
            val current = quarters.find { it.isCurrent }?.id ?: quarters.firstOrNull()?.id ?: return@onEach
            if (current != activeQuarterId) {
                activeQuarterId = current
                observeQuarterData(current)
            }
        }.launchIn(viewModelScope)
    }

    private fun observeQuarterData(quarterId: String) {
        quarterDataJob?.cancel()
        quarterDataJob = combine(
            repository.getAllDaysWithLessons(quarterId),
            repository.getSubjectSummaries(quarterId),
            repository.unseenNewMarkKeysFlow,
            repository.completedHomeworkKeysFlow
        ) { allDays, dbSummaries, unseenKeys, completedKeys ->
            HomeCombinedInput(allDays, dbSummaries, unseenKeys, completedKeys)
        }.onEach { input ->
            // Recompute if the state changed while we were off the main thread;
            // a plain assignment would revert e.g. isSyncing back to true.
            _uiState.updateWithRecompute { currentSnapshot ->
                withContext(Dispatchers.Default) {
                    computeHomeSnapshot(
                        current = currentSnapshot,
                        allDays = input.allDays,
                        dbSummaries = input.dbSummaries,
                        unseenKeys = input.unseenKeys,
                        completedKeys = input.completedKeys
                    )
                }
            }
        }.launchIn(viewModelScope)
    }

    private fun computeHomeSnapshot(
        current: HomeUiState,
        allDays: List<DayWithLessons>,
        dbSummaries: List<SubjectSummary>,
        unseenKeys: Set<String>,
        completedKeys: Set<String>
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
            .minByOrNull { it.second ?: LocalDate.MAX }
            ?.first

        val feedItems = mutableListOf<QuarterMarkFeedItem>()

        parsedPairs
            .sortedWith(compareByDescending<Pair<DayWithLessons, LocalDate?>> { it.second ?: LocalDate.MIN })
            .forEach { (day, _) ->
                day.lessons.forEachIndexed { lessonIdx, lesson ->
                    val numeric = lesson.numericGrades
                    if (numeric.isNotEmpty()) {
                        val markToken = lesson.mark ?: numeric.joinToString("/")
                        val key = NewMarkKeyBuilder.forLesson(
                            dayId = day.dayId,
                            lessonIndex = lessonIdx,
                            lessonNumber = lesson.number,
                            subject = lesson.subject,
                            markToken = markToken
                        )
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
        val liveSummaries = computeLiveSubjectSummaries(allDays)
        val effectiveSummaries = if (liveSummaries.isNotEmpty()) liveSummaries else dbSummaries
        val overall = overallAverageOf(effectiveSummaries)
        // Homeroom lessons exist in the schedule but are never attested: keep them
        // out of the at-risk list so "Классный час" does not show as a permanent
        // N/A risk the user can never resolve.
        val atRisk = effectiveSummaries.filter {
            !it.isAttested && !NonGradedSubjects.isNonGraded(it.subject)
        }

        return current.copy(
            // While a full-quarter sync is in flight we are rebuilding cache
            // week-by-week. Publishing intermediate values makes the GPA visibly
            // strobe (6.10 -> 9.00 -> 9.68 -> 9.18). Keep the last settled
            // headline numbers until the sync finishes; today/tomorrow/feed stay live.
            isLoadingQuarter = current.isSyncing,
            overallAverage = if (current.isSyncing) current.overallAverage else overall,
            atRiskSubjects = if (current.isSyncing) current.atRiskSubjects else atRisk,
            studentName = repository.getStudentName(),
            className = repository.getClassName(),
            schoolName = repository.getSchoolName(),
            isDemoMode = repository.isDemoMode(),
            todayDay = todayDay,
            tomorrowDay = tomorrowDay,
            quarterMarksFeed = feedItems,
            gpaTrend = if (current.isSyncing) current.gpaTrend else trend,
            unseenNewMarksCount = feedItems.count { it.isNew },
            calendarStatus = BelarusSchoolCalendar.getStatus(today = today, className = repository.getClassName()),
            completedHomeworkKeys = completedKeys,
            lastSyncTimestamp = repository.getLastSyncTimestamp()
        )
    }

    fun refresh(force: Boolean = true, silent: Boolean = false) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSyncing = true, syncError = null, syncErrorRes = null)
            try {
                val profileFailure = if (repository.getClassName().isNullOrBlank()) {
                    captureResult { repository.refreshProfile() }.exceptionOrNull()
                } else null
                // Safety net: a stuck sync must never leave isSyncing (and the
                // pull-to-refresh/loading pills) spinning forever.
                val result = withTimeoutOrNull(90_000L) {
                    captureResult { repository.syncDiary(force = force) }
                }
                    ?: Result.failure(java.io.IOException("Sync timed out"))
                val ex = result.exceptionOrNull() ?: profileFailure
                val captchaUrl = (ex as? CaptchaRequiredException)?.captchaUrl
                val needsVerification = ex is CaptchaRequiredException && captchaUrl != null
                val isExpired = ex is SessionExpiredException
                _uiState.value = _uiState.value.copy(
                    isSyncing = false,
                    syncError = null,
                    syncErrorRes = ex?.toAppError()?.messageRes,
                    showCaptchaDialog = needsVerification && !silent,
                    captchaUrl = captchaUrl,
                    verificationNeeded = needsVerification && silent,
                    sessionExpired = isExpired,
                    studentName = repository.getStudentName(),
                    className = repository.getClassName(),
                    schoolName = repository.getSchoolName(),
                    isDemoMode = repository.isDemoMode(),
                    calendarStatus = BelarusSchoolCalendar.getStatus(className = repository.getClassName()),
                    lastSyncTimestamp = repository.getLastSyncTimestamp()
                )
                // Force one settled snapshot now that isSyncing is false, so the
                // held headline figures are released with the final values.
                activeQuarterId?.let { observeQuarterData(it) }
            } finally {
                if (_uiState.value.isSyncing) {
                    _uiState.value = _uiState.value.copy(isSyncing = false)
                }
            }
        }
    }

    fun onCaptchaSolved(verifiedUrl: String? = null) {
        _uiState.value = _uiState.value.copy(
            showCaptchaDialog = false,
            captchaUrl = null,
            verificationNeeded = false,
            syncError = null,
            syncErrorRes = null
        )
        refresh(force = true)
    }

    /** Opens the verification sheet from the passive banner in the feed. */
    fun requestVerification() {
        val url = _uiState.value.captchaUrl ?: return
        _uiState.value = _uiState.value.copy(
            showCaptchaDialog = true,
            verificationNeeded = false,
            captchaUrl = url
        )
    }

    fun dismissCaptcha() {
        _uiState.value = _uiState.value.copy(
            showCaptchaDialog = false,
            captchaUrl = null,
            verificationNeeded = false
        )
    }

    fun acknowledgeSessionExpired() {
        _uiState.value = _uiState.value.copy(sessionExpired = false)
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
    val syncErrorRes: Int? = null,
    val showCaptchaDialog: Boolean = false,
    val captchaUrl: String? = null,
    val sessionExpired: Boolean = false,
    /** Background sync hit a captcha: banner instead of an interrupting dialog. */
    val verificationNeeded: Boolean = false,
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
        observeCompletedHomework()
        observeQuarters()
        observeCurrentWeek()
        // Opening the diary must not interrupt the user with a captcha dialog:
        // cached days render first, verification becomes a passive banner.
        sync(force = false, silent = true)
    }

    private fun observeCompletedHomework() {
        repository.completedHomeworkKeysFlow.onEach { completed ->
            updateState { it.copy(completedHomeworkKeys = completed) }
        }.launchIn(viewModelScope)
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
                syncErrorRes = null,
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
        quarterDataJob = combine(
            repository.getDaysWithLessons(quarterId, weekKey),
            repository.completedHomeworkKeysFlow
        ) { days, completed ->
            days to completed
        }.onEach { (days, completed) ->
            val upcoming = withContext(Dispatchers.Default) {
                days.flatMap { day ->
                    day.lessons.filter { it.looksLikeUpcomingTest && it.numericGrades.isEmpty() && !it.isAbsent }
                }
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
        force: Boolean = false,
        silent: Boolean = false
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
                    syncErrorRes = null,
                    currentWeekDate = weekDate,
                    selectedQuarterId = targetQuarterId
                )
            }
            val result = captureResult {
                repository.syncDiary(quarterId = targetQuarterId, force = force, weekDate = weekDate)
            }
            if (coroutineContext[Job]?.isActive == false) return@launch
            if (result.isFailure) {
                val ex = result.exceptionOrNull()
                val isCaptcha = ex is CaptchaRequiredException
                val captchaUrl = if (isCaptcha) {
                    (ex as? CaptchaRequiredException)?.captchaUrl
                        ?: SchoolsByRemoteDataSourceImpl.resolveCaptchaUrl(repository.getSubdomain())
                } else {
                    null
                }
                val isExpired = ex is SessionExpiredException
                updateState {
                    it.copy(
                        isSyncing = false,
                        syncError = null,
                        syncErrorRes = ex?.toAppError()?.messageRes,
                        showCaptchaDialog = isCaptcha && captchaUrl != null && !silent,
                        captchaUrl = captchaUrl,
                        verificationNeeded = isCaptcha && captchaUrl != null && silent,
                        sessionExpired = isExpired
                    )
                }
            } else {
                updateState {
                    it.copy(
                        isSyncing = false,
                        syncError = null,
                        syncErrorRes = null,
                        showCaptchaDialog = false,
                        captchaUrl = null,
                        verificationNeeded = false,
                        sessionExpired = false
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
                syncErrorRes = null,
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

    fun onCaptchaSolved(verifiedUrl: String? = null) {
        updateState { it.copy(showCaptchaDialog = false, captchaUrl = null, verificationNeeded = false, syncError = null, syncErrorRes = null) }
        sync(quarterId = _uiState.value.selectedQuarterId, weekDate = _uiState.value.currentWeekDate, force = true)
    }

    /** Opens the verification sheet from the passive banner. */
    fun requestVerification() {
        if (_uiState.value.captchaUrl == null) return
        updateState { it.copy(showCaptchaDialog = true, verificationNeeded = false) }
    }

    fun dismissCaptcha() {
        updateState { it.copy(showCaptchaDialog = false, captchaUrl = null, verificationNeeded = false) }
    }

    fun acknowledgeSessionExpired() {
        updateState { it.copy(sessionExpired = false) }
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
    val isLoadingQuarter: Boolean = false,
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
    val isPrefetchingWeeks: Boolean = false,
    val gradeLevel: Int? = null,
    val syncError: String? = null,
    val syncErrorRes: Int? = null,
    val showCaptchaDialog: Boolean = false,
    val captchaUrl: String? = null,
    val sessionExpired: Boolean = false,
    /** Background sync hit a captcha: banner instead of an interrupting dialog. */
    val verificationNeeded: Boolean = false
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
    private var pendingCaptchaAction: (() -> Unit)? = null

    init {
        observePrefetchState()
        observeQuarters()
        observeTermMarks()
    }

    private fun observePrefetchState() {
        repository.isPrefetchingWeeksFlow.onEach { prefetching ->
            _uiState.value = _uiState.value.copy(isPrefetchingWeeks = prefetching)
        }.launchIn(viewModelScope)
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
            _uiState.value = _uiState.value.copy(
                gpaTrend = if (_uiState.value.isLoadingQuarter) _uiState.value.gpaTrend else trend
            )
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

    fun syncTermMarks(silent: Boolean = true) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSyncingTermMarks = true, syncError = null, syncErrorRes = null)
            val result = captureResult { repository.syncTermMarks() }
            val ex = result.exceptionOrNull()
            val isCaptcha = ex is CaptchaRequiredException
            val captchaUrl = if (isCaptcha) {
                (ex as CaptchaRequiredException).captchaUrl
                    ?: SchoolsByRemoteDataSourceImpl.resolveCaptchaUrl(repository.getSubdomain())
            } else null
            if (isCaptcha) {
                pendingCaptchaAction = { syncTermMarks(silent) }
            } else if (ex == null) {
                pendingCaptchaAction = null
            }
            _uiState.value = _uiState.value.copy(
                isSyncingTermMarks = false,
                syncError = null,
                syncErrorRes = ex?.toAppError()?.messageRes,
                showCaptchaDialog = isCaptcha && captchaUrl != null && !silent,
                captchaUrl = captchaUrl,
                verificationNeeded = isCaptcha && captchaUrl != null && silent,
                sessionExpired = ex is SessionExpiredException,
                gradeLevel = BelarusSchoolCalendar.extractGradeLevel(repository.getClassName())
            )
        }
    }

    fun syncAllWeeks(silent: Boolean = true) {
        val qId = _uiState.value.selectedQuarterId ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSyncingWeeks = true,
                isLoadingQuarter = true,
                syncError = null,
                syncErrorRes = null
            )
            val result = captureResult { repository.syncAllWeeksForQuarter(qId) }
            val ex = result.exceptionOrNull()
            val isCaptcha = ex is CaptchaRequiredException
            val captchaUrl = if (isCaptcha) {
                (ex as CaptchaRequiredException).captchaUrl
                    ?: SchoolsByRemoteDataSourceImpl.resolveCaptchaUrl(repository.getSubdomain())
            } else null
            if (isCaptcha) {
                pendingCaptchaAction = { syncAllWeeks(silent) }
            } else if (ex == null) {
                pendingCaptchaAction = null
            }
            _uiState.value = _uiState.value.copy(
                isSyncingWeeks = false,
                syncError = null,
                syncErrorRes = ex?.toAppError()?.messageRes,
                showCaptchaDialog = isCaptcha && captchaUrl != null && !silent,
                captchaUrl = captchaUrl,
                verificationNeeded = isCaptcha && captchaUrl != null && silent,
                sessionExpired = ex is SessionExpiredException
            )
            // Release the held headline with one settled snapshot for the
            // currently selected quarter (the user may have switched quarters
            // while this sync was running).
            _uiState.value.selectedQuarterId?.let { selectedId ->
                observeSummaries(selectedId)
                observeDaysTrend(selectedId)
            }
        }
    }

    fun onCaptchaSolved(verifiedUrl: String? = null) {
        _uiState.value = _uiState.value.copy(showCaptchaDialog = false, captchaUrl = null, verificationNeeded = false, syncError = null, syncErrorRes = null)
        val action = pendingCaptchaAction
        pendingCaptchaAction = null
        action?.invoke()
    }

    /** Opens the verification sheet from the passive banner. */
    fun requestVerification() {
        if (_uiState.value.captchaUrl == null) return
        _uiState.value = _uiState.value.copy(showCaptchaDialog = true, verificationNeeded = false)
    }

    fun dismissCaptcha() {
        pendingCaptchaAction = null
        _uiState.value = _uiState.value.copy(showCaptchaDialog = false, captchaUrl = null, verificationNeeded = false)
    }

    fun acknowledgeSessionExpired() {
        _uiState.value = _uiState.value.copy(sessionExpired = false)
    }

    fun setSortMode(mode: SubjectSortMode) {
        _uiState.value = _uiState.value.copy(sortMode = mode)
    }

    fun selectQuarter(quarterId: String) {
        userSelectedQuarterExplicitly = true
        observedSelectedQuarterId = quarterId
        // Keep the previous quarter's headline figures until the new quarter's
        // first settled snapshot arrives, instead of flashing partial values
        // while its weeks stream in one by one. Lists keep showing the new
        // quarter live; only the headline is held.
        _uiState.value = _uiState.value.copy(
            selectedQuarterId = quarterId,
            isLoadingQuarter = true
        )
        observeSummaries(quarterId)
        observeDaysTrend(quarterId)
    }

    private fun observeSummaries(quarterId: String) {
        summaryJob?.cancel()
        summaryJob = combine(
            repository.getAllDaysWithLessons(quarterId),
            repository.getSubjectSummaries(quarterId)
        ) { allDays, rawList ->
            allDays to rawList
        }.onEach { (allDays, rawList) ->
            val currentTermMarks = _uiState.value.termMarks
            val currentQuarters = _uiState.value.quarters
            val isLoading = _uiState.value.isLoadingQuarter
            val (list, overall, atRisk) = withContext(Dispatchers.Default) {
                val live = computeLiveSubjectSummaries(allDays)
                val resolved = when {
                    live.isNotEmpty() -> live
                    rawList.isNotEmpty() -> rawList
                    else -> computeSummariesFromTermMarks(quarterId, currentTermMarks, currentQuarters)
                }
                val avg = overallAverageOf(resolved)
                val risk = resolved.filter {
                    !it.isAttested && !NonGradedSubjects.isNonGraded(it.subject)
                }
                Triple(resolved, avg, risk)
            }
            val settled = !_uiState.value.isSyncingWeeks
            _uiState.value = _uiState.value.copy(
                summaries = list,
                // Held while a quarter loads so the headline never strobes
                // through partial values; the list above stays live. The flag
                // is released by the first snapshot taken outside a week sync.
                isLoadingQuarter = if (settled) false else _uiState.value.isLoadingQuarter,
                overallAverage = if (isLoading && !settled) _uiState.value.overallAverage else overall,
                atRiskSubjects = if (isLoading && !settled) _uiState.value.atRiskSubjects else atRisk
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
data class NewsUiState(
    val isRefreshing: Boolean = false,
    val errorRes: Int? = null,
    val showCaptchaDialog: Boolean = false,
    val captchaUrl: String? = null,
    val sessionExpired: Boolean = false,
    /** Background refresh hit a captcha: banner instead of an interrupting dialog. */
    val verificationNeeded: Boolean = false
)

class NewsViewModel(private val repository: SchoolsByRepository) : ViewModel() {
    private val _news = MutableStateFlow<List<NewsItem>>(emptyList())
    val news: StateFlow<List<NewsItem>> = _news.asStateFlow()

    private val _uiState = MutableStateFlow(NewsUiState())
    val uiState: StateFlow<NewsUiState> = _uiState.asStateFlow()

    init {
        repository.getNews().onEach {
            _news.value = it
        }.launchIn(viewModelScope)
        // Eager creation must never surface an interrupting captcha dialog:
        // cached news renders first, verification becomes a passive banner.
        refresh(silent = true)
    }

    private var refreshJob: Job? = null

    fun refresh(silent: Boolean = false) {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRefreshing = true, errorRes = null)
            val result = captureResult { repository.syncNews() }
            val ex = result.exceptionOrNull()
            val isCaptcha = ex is CaptchaRequiredException
            val captchaUrl = if (isCaptcha) {
                (ex as CaptchaRequiredException).captchaUrl
                    ?: SchoolsByRemoteDataSourceImpl.resolveCaptchaUrl(repository.getSubdomain())
            } else null
            _uiState.value = _uiState.value.copy(
                isRefreshing = false,
                errorRes = ex?.toAppError()?.messageRes,
                showCaptchaDialog = isCaptcha && captchaUrl != null && !silent,
                captchaUrl = captchaUrl,
                verificationNeeded = isCaptcha && captchaUrl != null && silent,
                sessionExpired = ex is SessionExpiredException
            )
        }
    }

    fun onCaptchaSolved(verifiedUrl: String? = null) {
        _uiState.value = _uiState.value.copy(showCaptchaDialog = false, captchaUrl = null, verificationNeeded = false, errorRes = null)
        refresh(silent = true)
    }

    /** Opens the verification sheet from the passive banner. */
    fun requestVerification() {
        if (_uiState.value.captchaUrl == null) return
        _uiState.value = _uiState.value.copy(showCaptchaDialog = true, verificationNeeded = false)
    }

    fun dismissCaptcha() {
        _uiState.value = _uiState.value.copy(showCaptchaDialog = false, captchaUrl = null, verificationNeeded = false)
    }

    fun acknowledgeSessionExpired() {
        _uiState.value = _uiState.value.copy(sessionExpired = false)
    }
}

/**
 * Collapses duplicate rows for the same calendar date (week prefetches may store the
 * same day twice) keeping the entry with the most numeric grades, then sorts by date.
 */
internal fun dedupeDaysByDate(
    allDays: List<DayWithLessons>
): List<Pair<DayWithLessons, LocalDate?>> =
    allDays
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

/**
 * Headline quarter average: mean of per-subject averages, so every subject weighs the
 * same regardless of how many lessons it has. The trend chart uses the exact same
 * formula at every point so its last value always matches the headline number.
 */
internal fun overallAverageOf(summaries: List<SubjectSummary>): Double {
    val nonZero = summaries.filter {
        it.averageGrade > 0.0 && !NonGradedSubjects.isNonGraded(it.subject)
    }
    return if (nonZero.isNotEmpty()) nonZero.map { it.averageGrade }.average() else 0.0
}

internal fun buildQuarterGpaTrend(allDays: List<DayWithLessons>): List<GpaTrendPoint> {
    val formatter = DateTimeFormatter.ofPattern("dd.MM")
    val sorted = dedupeDaysByDate(allDays)

    // Running per-subject sums: the point value is the mean of subject averages,
    // mirroring overallAverageOf(computeLiveSubjectSummaries(...)).
    val subjectSums = mutableMapOf<String, Int>()
    val subjectCounts = mutableMapOf<String, Int>()
    var runningCount = 0
    val points = mutableListOf<GpaTrendPoint>()

    sorted.forEach { (day, date) ->
        val dayGrades = day.lessons.flatMap { it.numericGrades }
        if (dayGrades.isNotEmpty()) {
            day.lessons.forEach { lesson ->
                val grades = lesson.numericGrades
                if (grades.isNotEmpty()) {
                    subjectSums[lesson.subject] = (subjectSums[lesson.subject] ?: 0) + grades.sum()
                    subjectCounts[lesson.subject] = (subjectCounts[lesson.subject] ?: 0) + grades.size
                }
            }
            runningCount += dayGrades.size
            val subjectAverage = subjectSums.keys
                .mapNotNull { subject ->
                    val count = subjectCounts[subject] ?: 0
                    if (count > 0) (subjectSums[subject] ?: 0).toDouble() / count else null
                }
                .averageOrNull()
            val dayMarksSummary = day.lessons
                .filter { it.numericGrades.isNotEmpty() }
                .joinToString(", ") { it.mark ?: it.numericGrades.joinToString("/") }
                .ifBlank { dayGrades.joinToString(", ") }
            val label = date?.format(formatter) ?: day.label?.take(8).orEmpty()
            if (subjectAverage != null) {
                points.add(
                    GpaTrendPoint(
                        dateLabel = label,
                        average = subjectAverage,
                        lastMark = dayMarksSummary,
                        marksCount = runningCount
                    )
                )
            }
        }
    }
    return points
}

private fun List<Double>.averageOrNull(): Double? =
    if (isEmpty()) null else average()

internal fun computeLiveSubjectSummaries(allDays: List<DayWithLessons>): List<SubjectSummary> {
    if (allDays.isEmpty()) return emptyList()
    val dedupedDays = dedupeDaysByDate(allDays).map { it.first }

    val lessonsBySubject = dedupedDays
        .flatMap { it.lessons }
        .filterNot { it.isBlankSlot }
        .groupBy { it.subject }

    return lessonsBySubject.entries
        .sortedBy { it.key }
        .mapNotNull { (subject, lessons) ->
            val rawTokens = mutableListOf<String>()
            val expandedGrades = mutableListOf<Int>()
            var hasNonNumericPassOrExempt = false
            for (lesson in lessons) {
                val markStr = lesson.mark?.takeIf { it.isNotBlank() } ?: lesson.grade?.toString()
                if (markStr != null) {
                    val lowerMark = markStr.trim().lowercase(java.util.Locale.ROOT)
                    if (lowerMark == "з" || lowerMark.startsWith("зач") || lowerMark == "нз" || lowerMark.startsWith("осв")) {
                        hasNonNumericPassOrExempt = true
                    }
                    val parsed = GradeForecastCalculator.parseMarkString(markStr)
                    if (parsed.isNotEmpty()) {
                        rawTokens.add(markStr)
                        expandedGrades.addAll(parsed)
                    }
                }
            }
            // Skip pass/fail or exempt subjects with zero numeric marks so they do not
            // appear as false N/A risks. Real current-quarter subjects with 0 marks (e.g. PE)
            // stay visible as N/A (0/3).
            if (expandedGrades.isEmpty() && hasNonNumericPassOrExempt) return@mapNotNull null
            // Homeroom hour ("Кл. час") is scheduled but never attested: drop it
            // entirely so it never shows as an unfixable N/A subject or a
            // forecast risk. If it somehow carries a numeric mark, keep it.
            if (expandedGrades.isEmpty() && NonGradedSubjects.isNonGraded(subject)) return@mapNotNull null
            val forecast = if (expandedGrades.isNotEmpty()) {
                GradeForecastCalculator.predict(expandedGrades)
            } else {
                null
            }
            SubjectSummary(
                subject = subject,
                grades = expandedGrades,
                rawMarks = rawTokens,
                averageGrade = forecast?.average ?: 0.0,
                predictedGrade = forecast?.roundedMark ?: 0,
                isAttested = forecast?.isAttested ?: false,
                marksNeededForAttestation = forecast?.marksNeededForAttestation
                    ?: GradeForecastCalculator.MIN_MARKS_FOR_ATTESTATION
            )
        }
}
