package by.schoolbypro.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.MessageDialog
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.data.repository.SchoolsByRepository
import by.schoolbypro.domain.model.DayWithLessons
import by.schoolbypro.domain.model.SubjectSummary
import by.schoolbypro.forecast.GradeForecastCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

// ---------------- AUTH ----------------
data class AuthUiState(
    val isLoggedIn: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val studentName: String? = null,
    val schoolName: String? = null,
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
            schoolName = repository.getSchoolName()
        )
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun login(username: String, pass: String) {
        if (username.isBlank() || pass.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Введите логин и пароль")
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
                    schoolName = data.schoolName
                )
                // Initial sync after successful login
                repository.syncDiary(force = true)
                repository.syncNews()
                by.schoolbypro.worker.DiarySyncWorker.schedulePeriodicSync(by.schoolbypro.SchoolByApplication.instance)
            } else {
                val err = result.exceptionOrNull()?.message ?: "Ошибка входа"
                val isCaptcha = err.contains("капч", ignoreCase = true)
                val sub = repository.getSubdomain() ?: "gymn27minsk"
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

// ---------------- DIARY ----------------
data class DiaryUiState(
    val quarters: List<QuarterTab> = emptyList(),
    val selectedQuarterId: String? = null,
    val days: List<DayWithLessons> = emptyList(),
    val upcomingTests: List<Lesson> = emptyList(),
    val isSyncing: Boolean = false,
    val syncError: String? = null,
    val showCaptchaDialog: Boolean = false,
    val captchaUrl: String? = null,
    val prevWeekDate: java.time.LocalDate? = null,
    val nextWeekDate: java.time.LocalDate? = null,
    val currentWeekDate: java.time.LocalDate? = null,
    val currentWeekKey: String? = null
)

class DiaryViewModel(
    private val repository: SchoolsByRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiaryUiState())
    val uiState: StateFlow<DiaryUiState> = _uiState.asStateFlow()

    private var quarterDataJob: kotlinx.coroutines.Job? = null
    private var userSelectedQuarterExplicitly = false

    init {
        observeQuarters()
        observeCurrentWeek()
        sync(force = false)
    }

    private fun observeQuarters() {
        repository.getQuarters().onEach { quarters ->
            val current = quarters.find { it.isCurrent }?.id ?: quarters.firstOrNull()?.id
            val selected = if (userSelectedQuarterExplicitly && _uiState.value.selectedQuarterId != null && quarters.any { it.id == _uiState.value.selectedQuarterId }) {
                _uiState.value.selectedQuarterId
            } else {
                current
            }
            _uiState.value = _uiState.value.copy(
                quarters = quarters,
                selectedQuarterId = selected
            )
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
                _uiState.value = _uiState.value.copy(
                    prevWeekDate = week.prevWeekDate,
                    nextWeekDate = week.nextWeekDate,
                    currentWeekKey = weekKey,
                    currentWeekDate = week.weekDate ?: _uiState.value.currentWeekDate
                )
                _uiState.value.selectedQuarterId?.let { qId ->
                    observeQuarterData(qId, weekKey)
                }
            }
        }.launchIn(viewModelScope)
    }

    fun selectQuarter(quarterId: String) {
        userSelectedQuarterExplicitly = true
        quarterDataJob?.cancel()
        _uiState.value = _uiState.value.copy(
            selectedQuarterId = quarterId,
            currentWeekDate = null,
            currentWeekKey = null,
            prevWeekDate = null,
            nextWeekDate = null
        )
        observeQuarterData(quarterId, null)
        sync(quarterId = quarterId, weekDate = null, force = false)
    }

    private fun observeQuarterData(quarterId: String, weekKey: String? = _uiState.value.currentWeekKey) {
        quarterDataJob?.cancel()
        quarterDataJob = repository.getDaysWithLessons(quarterId, weekKey).onEach { days ->
            // Only upcoming tests that have not been graded yet
            val upcoming = days.flatMap { day ->
                day.lessons.filter { it.looksLikeUpcomingTest && it.grade == null && !it.isAbsent }
            }
            _uiState.value = _uiState.value.copy(days = days, upcomingTests = upcoming)
        }.launchIn(viewModelScope)
    }

    fun sync(quarterId: String? = null, weekDate: java.time.LocalDate? = null, force: Boolean = false) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            val targetQuarterId = quarterId ?: _uiState.value.selectedQuarterId
            val key = weekDate?.toString() ?: _uiState.value.currentWeekKey
            _uiState.value = _uiState.value.copy(
                isSyncing = true,
                syncError = null,
                currentWeekDate = weekDate,
                selectedQuarterId = targetQuarterId
            )
            val result = repository.syncDiary(quarterId = targetQuarterId, force = force, weekDate = weekDate)
            if (result.isFailure) {
                val err = result.exceptionOrNull()?.message.orEmpty()
                val isCaptcha = err.contains("капч", ignoreCase = true)
                val sub = repository.getSubdomain() ?: "gymn27minsk"
                _uiState.value = _uiState.value.copy(
                    isSyncing = false,
                    syncError = err,
                    showCaptchaDialog = isCaptcha,
                    captchaUrl = if (isCaptcha) "https://$sub.schools.by/captcha/" else null
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    isSyncing = false,
                    syncError = null,
                    showCaptchaDialog = false
                )
            }
        }
    }

    fun loadPrevWeek() {
        val date = _uiState.value.prevWeekDate ?: return
        val key = date.toString()
        _uiState.value = _uiState.value.copy(currentWeekDate = date, currentWeekKey = key)
        _uiState.value.selectedQuarterId?.let { qId -> observeQuarterData(qId, key) }
        sync(quarterId = _uiState.value.selectedQuarterId, weekDate = date)
    }

    fun loadNextWeek() {
        val date = _uiState.value.nextWeekDate ?: return
        val key = date.toString()
        _uiState.value = _uiState.value.copy(currentWeekDate = date, currentWeekKey = key)
        _uiState.value.selectedQuarterId?.let { qId -> observeQuarterData(qId, key) }
        sync(quarterId = _uiState.value.selectedQuarterId, weekDate = date)
    }

    fun loadCurrentWeek() {
        _uiState.value = _uiState.value.copy(currentWeekDate = null, currentWeekKey = null)
        sync(quarterId = _uiState.value.selectedQuarterId, weekDate = null)
    }

    fun syncAllWeeks() {
        val qId = _uiState.value.selectedQuarterId ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSyncing = true)
            repository.syncAllWeeksForQuarter(qId)
            _uiState.value = _uiState.value.copy(isSyncing = false)
        }
    }

    fun onCaptchaSolved() {
        _uiState.value = _uiState.value.copy(showCaptchaDialog = false, syncError = null)
        sync(quarterId = _uiState.value.selectedQuarterId, weekDate = _uiState.value.currentWeekDate)
    }

    fun openCaptcha() {
        val sub = repository.getSubdomain() ?: "gymn27minsk"
        _uiState.value = _uiState.value.copy(
            showCaptchaDialog = true,
            captchaUrl = "https://$sub.schools.by/captcha/"
        )
    }

    fun dismissCaptcha() {
        _uiState.value = _uiState.value.copy(showCaptchaDialog = false)
    }
}

// ---------------- ANALYTICS ----------------
data class AnalyticsUiState(
    val selectedQuarterId: String? = null,
    val quarters: List<QuarterTab> = emptyList(),
    val summaries: List<SubjectSummary> = emptyList(),
    val overallAverage: Double = 0.0,
    val atRiskSubjects: List<SubjectSummary> = emptyList(),
    val simulationSubject: SubjectSummary? = null,
    val simulatedGrades: List<Int> = emptyList(),
    val simulatedAverage: Double = 0.0,
    val simulatedPredictedMark: Int = 0,
    val termMarks: List<by.schoolbypro.data.model.TermMarkItem> = emptyList(),
    val isSyncingTermMarks: Boolean = false,
    val isSyncingWeeks: Boolean = false,
    val showTermMarksTab: Boolean = false
)

class AnalyticsViewModel(
    private val repository: SchoolsByRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyticsUiState())
    val uiState: StateFlow<AnalyticsUiState> = _uiState.asStateFlow()

    private var summaryJob: kotlinx.coroutines.Job? = null
    private var userSelectedQuarterExplicitly = false

    init {
        observeQuarters()
        observeTermMarks()
    }

    private fun observeQuarters() {
        repository.getQuarters().onEach { quarters ->
            val current = quarters.find { it.isCurrent }?.id ?: quarters.firstOrNull()?.id
            val selected = if (userSelectedQuarterExplicitly && _uiState.value.selectedQuarterId != null && quarters.any { it.id == _uiState.value.selectedQuarterId }) {
                _uiState.value.selectedQuarterId
            } else {
                current
            }
            _uiState.value = _uiState.value.copy(
                quarters = quarters,
                selectedQuarterId = selected
            )
            selected?.let { observeSummaries(it) }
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
            _uiState.value = _uiState.value.copy(isSyncingTermMarks = false)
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

    fun setTab(showTermMarks: Boolean) {
        _uiState.value = _uiState.value.copy(showTermMarksTab = showTermMarks)
    }

    fun selectQuarter(quarterId: String) {
        userSelectedQuarterExplicitly = true
        _uiState.value = _uiState.value.copy(selectedQuarterId = quarterId)
        observeSummaries(quarterId)
    }

    private fun observeSummaries(quarterId: String) {
        summaryJob?.cancel()
        summaryJob = repository.getSubjectSummaries(quarterId).onEach { rawList ->
            val list = if (rawList.isNotEmpty()) {
                rawList
            } else {
                computeSummariesFromTermMarks(quarterId, _uiState.value.termMarks, _uiState.value.quarters)
            }
            // Official average grade across subjects' predicted/quarter marks
            val subjectsWithMark = list.filter { it.predictedGrade > 0 }
            val overall = if (subjectsWithMark.isNotEmpty()) {
                subjectsWithMark.map { it.predictedGrade.toDouble() }.average()
            } else {
                val nonZero = list.filter { it.averageGrade > 0.0 }
                if (nonZero.isNotEmpty()) nonZero.map { it.averageGrade }.average() else 0.0
            }
            val atRisk = list.filter { !it.isAttested && it.grades.isNotEmpty() }
            _uiState.value = _uiState.value.copy(
                summaries = list,
                overallAverage = overall,
                atRiskSubjects = atRisk
            )
        }.launchIn(viewModelScope)
    }

    private fun computeSummariesFromTermMarks(
        quarterId: String,
        termMarks: List<by.schoolbypro.data.model.TermMarkItem>,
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
                averageGrade = mark.toDouble(),
                predictedGrade = mark,
                isAttested = true,
                marksNeededForAttestation = 0
            )
        }
    }

    fun startSimulation(subject: SubjectSummary) {
        _uiState.value = _uiState.value.copy(
            simulationSubject = subject,
            simulatedGrades = subject.grades,
            simulatedAverage = subject.averageGrade,
            simulatedPredictedMark = subject.predictedGrade
        )
    }

    fun addSimulatedGrade(grade: Int) {
        val currentSim = _uiState.value.simulatedGrades + grade
        val forecast = GradeForecastCalculator.predict(currentSim)
        _uiState.value = _uiState.value.copy(
            simulatedGrades = currentSim,
            simulatedAverage = forecast?.average ?: 0.0,
            simulatedPredictedMark = forecast?.roundedMark ?: 0
        )
    }

    fun removeLastSimulatedGrade() {
        val subject = _uiState.value.simulationSubject ?: return
        val currentSim = _uiState.value.simulatedGrades
        if (currentSim.size > subject.grades.size) {
            val updated = currentSim.dropLast(1)
            val forecast = GradeForecastCalculator.predict(updated)
            _uiState.value = _uiState.value.copy(
                simulatedGrades = updated,
                simulatedAverage = forecast?.average ?: 0.0,
                simulatedPredictedMark = forecast?.roundedMark ?: 0
            )
        }
    }

    fun resetSimulation() {
        val subject = _uiState.value.simulationSubject ?: return
        startSimulation(subject)
    }

    fun closeSimulation() {
        _uiState.value = _uiState.value.copy(simulationSubject = null)
    }
}

// ---------------- NEWS & MESSAGES ----------------
class NewsViewModel(private val repository: SchoolsByRepository) : ViewModel() {
    private val _news = MutableStateFlow<List<NewsItem>>(emptyList())
    val news: StateFlow<List<NewsItem>> = _news.asStateFlow()

    init {
        repository.getNews().onEach {
            _news.value = it
            if (it.isEmpty()) {
                refresh()
            }
        }.launchIn(viewModelScope)
    }

    fun refresh() {
        viewModelScope.launch { repository.syncNews() }
    }
}

class MessagesViewModel(private val repository: SchoolsByRepository) : ViewModel() {
    private val _dialogs = MutableStateFlow<List<MessageDialog>>(emptyList())
    val dialogs: StateFlow<List<MessageDialog>> = _dialogs.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val result = repository.getMessages()
            if (result.isSuccess) {
                _dialogs.value = result.getOrThrow()
            }
        }
    }
}
