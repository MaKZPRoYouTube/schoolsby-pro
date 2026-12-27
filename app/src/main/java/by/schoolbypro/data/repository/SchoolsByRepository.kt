package by.schoolbypro.data.repository

import androidx.room.withTransaction
import by.schoolbypro.data.db.AppDatabase
import by.schoolbypro.data.db.DayEntryEntity
import by.schoolbypro.data.db.LessonEntity
import by.schoolbypro.data.db.NewsEntity
import by.schoolbypro.data.db.QuarterEntity
import by.schoolbypro.data.db.SubjectSummaryEntity
import by.schoolbypro.data.db.TermMarkEntity
import by.schoolbypro.data.db.dayIdLikePrefix
import by.schoolbypro.data.demo.DemoSchoolData
import by.schoolbypro.data.model.DiaryContainer
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.LoginResult
import by.schoolbypro.data.model.MessageDialog
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.data.model.WeekEntry
import by.schoolbypro.data.network.CaptchaRequiredException
import by.schoolbypro.data.network.NotAuthenticatedException
import by.schoolbypro.data.network.PersistentCookieJar
import by.schoolbypro.data.network.SchoolsByRemoteDataSource
import by.schoolbypro.data.network.SessionExpiredException
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.domain.NonGradedSubjects
import by.schoolbypro.domain.model.DayWithLessons
import by.schoolbypro.domain.model.NewMarkEvent
import by.schoolbypro.domain.model.NewMarkKeyBuilder
import by.schoolbypro.domain.model.SubjectSummary
import by.schoolbypro.forecast.GradeForecastCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicLong

/** Week metadata and the exact Room keys it describes, published together after a successful write. */
data class LoadedWeek(val quarterId: String, val key: String, val entry: WeekEntry)

interface SchoolsByRepository {
    fun isUserLoggedIn(): Boolean
    fun isDemoMode(): Boolean
    fun getStudentName(): String?
    fun getSchoolName(): String?
    fun getClassName(): String?
    fun getSubdomain(): String?
    fun getPupilId(): String?
    fun getLastSyncTimestamp(): Long

    suspend fun login(username: String, password: String): Result<LoginResult>
    suspend fun enterDemoMode(): Result<LoginResult>
    suspend fun refreshProfile(): Result<Unit>
    fun logout()
    fun expireSession()

    fun getQuarters(): Flow<List<QuarterTab>>
    fun getDaysWithLessons(quarterId: String, weekId: String? = null): Flow<List<DayWithLessons>>
    fun getAllDaysWithLessons(quarterId: String): Flow<List<DayWithLessons>>
    fun getSubjectSummaries(quarterId: String): Flow<List<SubjectSummary>>
    fun getUpcomingTests(quarterId: String): Flow<List<Lesson>>
    fun getNews(): Flow<List<NewsItem>>
    suspend fun getMessages(): Result<List<MessageDialog>>
    fun getTermMarks(): Flow<List<TermMarkItem>>
    suspend fun syncTermMarks(): Result<Unit>

    val currentWeek: StateFlow<LoadedWeek?>
    val isPrefetchingWeeksFlow: StateFlow<Boolean>
    val completedHomeworkKeysFlow: StateFlow<Set<String>>
    val unseenNewMarkKeysFlow: StateFlow<Set<String>>

    suspend fun syncDiary(
        quarterId: String? = null,
        force: Boolean = false,
        weekDate: LocalDate? = null
    ): Result<List<NewMarkEvent>>
    suspend fun syncAllWeeksForQuarter(quarterId: String): Result<Unit>
    suspend fun syncNews(): Result<Unit>

    fun getCompletedHomeworkKeys(): Set<String>
    fun setHomeworkCompleted(lessonKey: String, completed: Boolean): Set<String>

    fun getUnseenNewMarkKeys(): Set<String>
    fun markAllMarksSeen()
    fun markSingleMarkSeen(key: String)
}

class SchoolsByRepositoryImpl(
    private val remoteDataSource: SchoolsByRemoteDataSource,
    private val database: AppDatabase,
    private val sessionStorage: SessionStorage,
    private val cookieJar: PersistentCookieJar
) : SchoolsByRepository {

    private val diaryDao = database.diaryDao()
    private val summaryDao = database.subjectSummaryDao()
    private val newsDao = database.newsDao()
    private val termMarkDao = database.termMarkDao()

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var backgroundPrefetchJob: Job? = null
    private var backgroundTermMarksJob: Job? = null
    private val prefetchGeneration = AtomicLong(0L)
    private val sessionGeneration = AtomicLong(0L)

    private val _currentWeek = MutableStateFlow<LoadedWeek?>(null)
    override val currentWeek: StateFlow<LoadedWeek?> = _currentWeek.asStateFlow()
    private val _isPrefetchingWeeks = MutableStateFlow(false)
    override val isPrefetchingWeeksFlow: StateFlow<Boolean> = _isPrefetchingWeeks.asStateFlow()
    override val completedHomeworkKeysFlow: StateFlow<Set<String>>
        get() = sessionStorage.completedHomeworkKeysFlow
    override val unseenNewMarkKeysFlow: StateFlow<Set<String>>
        get() = sessionStorage.unseenNewMarkKeysFlow

    private val syncMutex = Mutex()
    private val termMarksMutex = Mutex()
    private val newsMutex = Mutex()

    @Volatile
    private var lastDefaultDiarySyncAt: Long = 0L

    @Volatile
    private var lastTermMarksSyncAt: Long = 0L

    override fun isUserLoggedIn(): Boolean = sessionStorage.isLoggedIn()
    override fun isDemoMode(): Boolean = sessionStorage.isDemoMode()
    override fun getStudentName(): String? = sessionStorage.getPupilName()
    override fun getSchoolName(): String? = sessionStorage.getSchoolName()
    override fun getClassName(): String? = sessionStorage.getClassName()
    override fun getSubdomain(): String? = sessionStorage.getSubdomain()
    override fun getPupilId(): String? = sessionStorage.getPupilId()
    override fun getLastSyncTimestamp(): Long = sessionStorage.getLastSyncTimestamp()

    override fun getCompletedHomeworkKeys(): Set<String> = sessionStorage.getCompletedHomeworkKeys()
    override fun setHomeworkCompleted(lessonKey: String, completed: Boolean): Set<String> {
        sessionStorage.setHomeworkCompleted(lessonKey, completed)
        return sessionStorage.getCompletedHomeworkKeys()
    }

    override fun getUnseenNewMarkKeys(): Set<String> = sessionStorage.getUnseenNewMarkKeys()
    override fun markAllMarksSeen() = sessionStorage.clearUnseenNewMarkKeys()
    override fun markSingleMarkSeen(key: String) = sessionStorage.removeUnseenNewMarkKey(key)

    override suspend fun login(username: String, password: String): Result<LoginResult> {
        val previousPupilId = sessionStorage.getPupilId()
        // Re-arm cookie intake before the portal login round-trip: logout/expiry
        // disarmed it so late responses from the previous session cannot resurrect
        // a session cookie, and the login response itself must be accepted.
        cookieJar.acceptCookiesForNewLogin()
        val result = remoteDataSource.login(username, password)
        if (result.isSuccess) {
            // New session: invalidate any pending async clear from a previous logout.
            sessionGeneration.incrementAndGet()
            sessionStorage.setDemoMode(false)
            val loginResult = result.getOrThrow()
            // A null previous id means "signed out": logout() wipes asynchronously
            // and the generation bump above cancels a still-pending wipe, so the
            // wipe has to happen here whenever the incoming pupil differs —
            // including when the previous pupil id is already gone from storage
            // but their rows are still in the database (process death before the
            // async wipe, or a cancelled wipe). Same pupil after session expiry
            // keeps the cache because expireSession() retains the pupil id.
            if (previousPupilId != loginResult.pupilId) {
                cancelActiveBackgroundWork()
                lastDefaultDiarySyncAt = 0L
                lastTermMarksSyncAt = 0L
                _currentWeek.value = null
                syncMutex.withLock {
                    termMarksMutex.withLock {
                        // Room forbids clearAllTables() on the main thread.
                        kotlinx.coroutines.withContext(Dispatchers.IO) {
                            database.clearAllTables()
                        }
                    }
                }
                sessionStorage.clearUnseenNewMarkKeys()
                sessionStorage.clearCompletedHomework()
            }
            sessionStorage.saveSession(
                subdomain = loginResult.subdomain,
                pupilId = loginResult.pupilId,
                pupilName = loginResult.pupilName,
                schoolName = loginResult.schoolName,
                sessionCookie = sessionStorage.getSessionCookie(),
                csrfToken = sessionStorage.getCsrfToken()
            )
            sessionStorage.saveProfileDetails(
                pupilName = loginResult.pupilName,
                schoolName = loginResult.schoolName,
                className = loginResult.className
            )
        }
        return result
    }

    override suspend fun enterDemoMode(): Result<LoginResult> {
        sessionGeneration.incrementAndGet()
        cancelActiveBackgroundWork()
        lastDefaultDiarySyncAt = 0L
        lastTermMarksSyncAt = 0L
        _currentWeek.value = null
        syncMutex.withLock {
            termMarksMutex.withLock {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    database.clearAllTables()
                }
            }
        }
        sessionStorage.clearUnseenNewMarkKeys()
        cookieJar.clear()

        val loginResult = DemoSchoolData.loginResult()
        sessionStorage.saveSession(
            subdomain = loginResult.subdomain,
            pupilId = loginResult.pupilId,
            pupilName = loginResult.pupilName,
            schoolName = loginResult.schoolName,
            sessionCookie = "demo_session",
            csrfToken = "demo_csrf"
        )
        sessionStorage.saveProfileDetails(
            pupilName = loginResult.pupilName,
            schoolName = loginResult.schoolName,
            className = loginResult.className
        )
        sessionStorage.setDemoMode(true)

        val quarters = DemoSchoolData.quarters()
        diaryDao.insertQuarters(
            quarters.map {
                QuarterEntity(
                    id = it.id,
                    pupilId = loginResult.pupilId,
                    label = it.label,
                    isCurrent = it.isCurrent
                )
            }
        )
        val activeQuarterId = quarters.firstOrNull { it.isCurrent }?.id ?: quarters.first().id
        val firstWeek = DemoSchoolData.getWeeksForQuarter(activeQuarterId).first()
        val weekKey = extractCanonicalWeekKey(firstWeek, firstWeek.weekDate)
        saveWeekData(
            quarterId = activeQuarterId,
            weekKey = weekKey,
            week = firstWeek,
            subdomain = loginResult.subdomain,
            existingGradeKeys = emptySet(),
            newMarkEvents = mutableListOf()
        )
        _currentWeek.value = LoadedWeek(activeQuarterId, weekKey, firstWeek)
        recalculateSummaries(loginResult.pupilId, activeQuarterId)
        sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())

        return Result.success(loginResult)
    }

    override suspend fun refreshProfile(): Result<Unit> {
        if (sessionStorage.isDemoMode()) {
            val demo = DemoSchoolData.loginResult()
            sessionStorage.saveProfileDetails(
                pupilName = demo.pupilName,
                schoolName = demo.schoolName,
                className = demo.className
            )
            return Result.success(Unit)
        }
        val subdomain = sessionStorage.getSubdomain() ?: return Result.failure(NotAuthenticatedException("Missing school subdomain"))
        val pupilId = sessionStorage.getPupilId() ?: return Result.failure(NotAuthenticatedException("Missing pupil id"))
        val result = remoteDataSource.getPupilProfile(subdomain, pupilId)
        result.onSuccess { profile ->
            sessionStorage.saveProfileDetails(
                pupilName = profile.pupilName,
                schoolName = profile.schoolName,
                className = profile.className
            )
        }
        return result.map { Unit }
    }

    private fun cancelActiveBackgroundWork() {
        prefetchGeneration.incrementAndGet()
        backgroundPrefetchJob?.cancel()
        backgroundPrefetchJob = null
        _isPrefetchingWeeks.value = false
        backgroundTermMarksJob?.cancel()
        backgroundTermMarksJob = null
    }

    override fun expireSession() {
        cancelActiveBackgroundWork()
        lastDefaultDiarySyncAt = 0L
        lastTermMarksSyncAt = 0L
        cookieJar.expire()
        sessionStorage.expireSession()
    }

    override fun logout() {
        cancelActiveBackgroundWork()
        lastDefaultDiarySyncAt = 0L
        lastTermMarksSyncAt = 0L
        _currentWeek.value = null
        sessionStorage.clearSession()
        cookieJar.clear()
        // The clear runs async under the sync mutexes; guard it with the session
        // generation so a fast re-login (or demo entry) cancels the wipe instead
        // of deleting freshly synced data.
        val generationAtLogout = sessionGeneration.incrementAndGet()
        repoScope.launch {
            syncMutex.withLock {
                termMarksMutex.withLock {
                    if (sessionGeneration.get() == generationAtLogout) {
                        runCatching { database.clearAllTables() }
                    }
                }
            }
        }
    }

    companion object {
        val DEFAULT_QUARTERS = listOf(
            QuarterTab(id = "1", label = "1", isCurrent = true),
            QuarterTab(id = "2", label = "2", isCurrent = false),
            QuarterTab(id = "3", label = "3", isCurrent = false),
            QuarterTab(id = "4", label = "4", isCurrent = false)
        )

        private val diaryWeekIds = Regex("^(?:db_week_)?(\\d+)_(\\d+)(?:_|$)")

        internal fun weekBelongsToQuarter(weekId: String?, quarterId: String, pupilId: String? = null): Boolean {
            if (weekId.isNullOrBlank()) return true
            diaryWeekIds.find(weekId)?.let { match ->
                val (pupil, quarter) = match.destructured
                return quarter == quarterId && (pupilId == null || pupil == pupilId)
            }
            val boundaryRegex = Regex("_${Regex.escape(quarterId)}(?:_|$)")
            if (boundaryRegex.containsMatchIn(weekId)) return true
            // Ids without any numeric segment (e.g. legacy "week_current" keys) carry no
            // quarter to verify against — failing closed would break sync if the portal
            // ever renames its week ids, so unknown formats are allowed through.
            return !Regex("_\\d+(?:_|$)").containsMatchIn(weekId)
        }

        internal fun parseStoredHomeworkLinks(raw: String): List<String> {
            if (raw.isBlank()) return emptyList()
            return if (raw.contains("\n")) {
                raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            } else {
                raw.split(Regex(",(?=https?://|/)")).map { it.trim() }.filter { it.isNotEmpty() }
            }
        }
    }

    override fun getQuarters(): Flow<List<QuarterTab>> {
        val pupilId = sessionStorage.getPupilId() ?: return flowOf(DEFAULT_QUARTERS)
        return diaryDao.getQuarters(pupilId).map { entities ->
            if (entities.isEmpty()) {
                DEFAULT_QUARTERS
            } else {
                entities.map {
                    QuarterTab(id = it.id, label = it.label, isCurrent = it.isCurrent)
                }
            }
        }.distinctUntilChanged()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getDaysWithLessons(quarterId: String, weekId: String?): Flow<List<DayWithLessons>> {
        val targetWeekId = weekId?.takeIf { it.isNotBlank() }
        val today = LocalDate.now()
        val currentWeekMonday = today.minusDays((today.dayOfWeek.value - 1).toLong()).toString()
        return diaryDao.getDaysForQuarter(quarterId, targetWeekId, currentWeekMonday).flatMapLatest { dayEntities ->
            if (dayEntities.isEmpty()) {
                flowOf(emptyList())
            } else {
                val effectiveWeekId = targetWeekId ?: dayEntities.firstOrNull()?.weekId ?: ""
                val prefix = dayIdLikePrefix(quarterId, effectiveWeekId)
                diaryDao.getLessonsForDayPrefix(prefix).map { lessonEntities ->
                    val lessonsByDayId = lessonEntities.groupBy { it.dayId }
                    dayEntities.map { dayEntity ->
                        val domainLessons = lessonsByDayId[dayEntity.id].orEmpty()
                            .sortedBy { NewMarkKeyBuilder.extractLessonIndex(it.id, it.dayId, it.number) }
                            .map { it.toDomain() }
                            .filterNot { it.isBlankSlot }
                        DayWithLessons(
                            dayId = dayEntity.id,
                            label = dayEntity.label,
                            lessons = domainLessons,
                            dateIso = dayEntity.dateIso
                        )
                    }
                }
            }
        }
    }

    override fun getAllDaysWithLessons(quarterId: String): Flow<List<DayWithLessons>> {
        return combine(
            diaryDao.getAllDaysForQuarter(quarterId),
            diaryDao.getAllLessonsForQuarter(quarterId)
        ) { dayEntities, lessonEntities ->
            val lessonsByDayId = lessonEntities.groupBy { it.dayId }
            dayEntities.map { dayEntity ->
                val sortedLessons = lessonsByDayId[dayEntity.id].orEmpty()
                    .sortedBy { NewMarkKeyBuilder.extractLessonIndex(it.id, it.dayId, it.number) }
                    .map { it.toDomain() }
                    .filterNot { it.isBlankSlot }
                DayWithLessons(
                    dayId = dayEntity.id,
                    label = dayEntity.label,
                    lessons = sortedLessons,
                    dateIso = dayEntity.dateIso
                )
            }
        }
    }

    override fun getSubjectSummaries(quarterId: String): Flow<List<SubjectSummary>> {
        val pupilId = sessionStorage.getPupilId() ?: return flowOf(emptyList())
        return summaryDao.getSummaries(pupilId, quarterId).map { entities ->
            entities.mapNotNull { entity ->
                val rawMarks = if (entity.rawMarksJoined.isNotBlank()) {
                    entity.rawMarksJoined.split("|").filter { it.isNotBlank() }
                } else {
                    emptyList()
                }
                val gradesList = if (rawMarks.isNotEmpty()) {
                    rawMarks.flatMap { GradeForecastCalculator.parseMarkString(it) }
                } else if (entity.gradesCommaSeparated.isNotBlank()) {
                    entity.gradesCommaSeparated.split(",").mapNotNull { g -> g.trim().toIntOrNull() }
                } else {
                    emptyList()
                }
                val recalculated = GradeForecastCalculator.predict(gradesList)
                if (gradesList.isEmpty() && NonGradedSubjects.isNonGraded(entity.subject)) {
                    return@mapNotNull null
                }
                SubjectSummary(
                    subject = entity.subject,
                    grades = gradesList,
                    rawMarks = if (rawMarks.isNotEmpty()) rawMarks else gradesList.map { it.toString() },
                    averageGrade = recalculated?.average ?: entity.averageGrade,
                    predictedGrade = recalculated?.roundedMark ?: entity.predictedGrade,
                    isAttested = recalculated?.isAttested ?: entity.isAttested,
                    marksNeededForAttestation = recalculated?.marksNeededForAttestation ?: entity.marksNeededForAttestation
                )
            }
        }
    }

    override fun getUpcomingTests(quarterId: String): Flow<List<Lesson>> {
        return diaryDao.getUpcomingTests(quarterId).map { entities ->
            entities.map { it.toDomain() }.filterNot { it.isBlankSlot }
        }
    }

    override fun getNews(): Flow<List<NewsItem>> {
        return newsDao.getAllNews().map { entities ->
            entities.map {
                NewsItem(
                    id = it.id,
                    title = it.title,
                    date = it.date,
                    snippet = it.snippet,
                    url = it.url
                )
            }
        }
    }

    override suspend fun getMessages(): Result<List<MessageDialog>> {
        val subdomain = sessionStorage.getSubdomain()
            ?: return Result.failure(NotAuthenticatedException("Not authenticated"))
        return remoteDataSource.getMessages(subdomain)
    }

    override fun getTermMarks(): Flow<List<TermMarkItem>> {
        val pupilId = sessionStorage.getPupilId() ?: return flowOf(emptyList())
        return termMarkDao.getTermMarks(pupilId).map { entities ->
            entities.map {
                TermMarkItem(
                    subject = it.subject,
                    quarter1 = it.quarter1,
                    quarter2 = it.quarter2,
                    quarter3 = it.quarter3,
                    quarter4 = it.quarter4,
                    yearMark = it.yearMark,
                    examMark = it.examMark,
                    finalMark = it.finalMark
                )
            }
        }
    }

    override suspend fun syncTermMarks(): Result<Unit> = termMarksMutex.withLock {
        val pupilId = sessionStorage.getPupilId() ?: return@withLock Result.failure(NotAuthenticatedException("Missing pupil id"))
        if (sessionStorage.isDemoMode()) {
            val entities = DemoSchoolData.getTermMarks().map {
                TermMarkEntity(
                    id = "${pupilId}_${it.subject}",
                    pupilId = pupilId,
                    subject = it.subject,
                    quarter1 = it.quarter1,
                    quarter2 = it.quarter2,
                    quarter3 = it.quarter3,
                    quarter4 = it.quarter4,
                    yearMark = it.yearMark,
                    examMark = it.examMark,
                    finalMark = it.finalMark
                )
            }
            termMarkDao.replaceTermMarks(pupilId, entities)
            lastTermMarksSyncAt = System.currentTimeMillis()
            return@withLock Result.success(Unit)
        }

        val now = System.currentTimeMillis()
        if (now - lastTermMarksSyncAt < 15_000L) {
            return@withLock Result.success(Unit)
        }
        val subdomain = sessionStorage.getSubdomain() ?: return@withLock Result.failure(NotAuthenticatedException("Missing school subdomain"))

        val result = remoteDataSource.getDiaryLastPage(subdomain, pupilId)
        if (result.isSuccess) {
            val items = result.getOrThrow()
            // A real report card without grades still lists the subjects. Never
            // replace a saved report or throttle retries for an unrecognized page.
            if (items.isEmpty()) return@withLock Result.failure(IOException("Report card has no subjects"))
            val entities = items.map {
                TermMarkEntity(
                    id = "${pupilId}_${it.subject}",
                    pupilId = pupilId,
                    subject = it.subject,
                    quarter1 = it.quarter1,
                    quarter2 = it.quarter2,
                    quarter3 = it.quarter3,
                    quarter4 = it.quarter4,
                    yearMark = it.yearMark,
                    examMark = it.examMark,
                    finalMark = it.finalMark
                )
            }
            termMarkDao.replaceTermMarks(pupilId, entities)
            lastTermMarksSyncAt = System.currentTimeMillis()
            return@withLock Result.success(Unit)
        }
        return@withLock Result.failure(result.exceptionOrNull() ?: IOException("Failed to load the last page"))
    }

    private fun DiaryContainer.resolveTabs(pupilId: String, cached: List<QuarterEntity>): List<QuarterEntity> {
        val current = quarters.singleOrNull { it.isCurrent } ?: return cached
        if (quarters.size != 4 || quarters.any { it.id.isBlank() } || quarters.distinctBy { it.id }.size != 4) {
            return cached
        }
        // A redirect to one quarter cannot establish the boundaries of a new school year.
        // Keep known ids in their original positions even if the calendar suggests others.
        if (hasInferredIds && cached.isNotEmpty()) {
            if (cached.none { it.id == current.id }) return cached
            return cached.map { it.copy(isCurrent = it.id == current.id) }
        }
        return quarters.map { QuarterEntity(it.id, pupilId, it.label, it.isCurrent) }
    }

    // Maintenance pages can arrive with HTTP 200. A valid school week can have
    // days with no lessons, but without any day rows there is nothing safe to cache.
    private suspend fun fetchDiaryWeek(
        subdomain: String,
        pupilId: String,
        quarterId: String,
        weekDate: LocalDate?
    ): Result<WeekEntry> {
        val result = remoteDataSource.getDiaryWeek(subdomain, pupilId, quarterId, weekDate)
        val week = result.getOrNull() ?: return result
        if (week.days.isEmpty()) return Result.failure(IOException("Diary response has no days"))
        if (!weekBelongsToQuarter(week.weekId, quarterId, pupilId)) {
            return Result.failure(IOException("Diary week does not match the requested pupil and quarter"))
        }
        return result
    }

    override suspend fun syncDiary(
        quarterId: String?,
        force: Boolean,
        weekDate: LocalDate?
    ): Result<List<NewMarkEvent>> = syncMutex.withLock {
        if (sessionStorage.isDemoMode()) {
            return@withLock syncDemoDiaryLocked(quarterId, force, weekDate)
        }

        val subdomain = sessionStorage.getSubdomain()
            ?: return@withLock Result.failure(NotAuthenticatedException("Missing school subdomain"))
        val pupilId = sessionStorage.getPupilId()
            ?: return@withLock Result.failure(NotAuthenticatedException("Missing pupil id"))

        val cachedQuarters = diaryDao.getQuarters(pupilId).firstOrNull().orEmpty()
        val targetQuarter = if (quarterId != null) {
            cachedQuarters.find { it.id == quarterId }
        } else {
            cachedQuarters.find { it.isCurrent } ?: cachedQuarters.firstOrNull()
        }

        val now = System.currentTimeMillis()
        val isDefaultCurrentTarget = weekDate == null && (quarterId == null || targetQuarter?.isCurrent == true)
        if (!force && isDefaultCurrentTarget &&
            _currentWeek.value != null && now - lastDefaultDiarySyncAt < 20_000L
        ) {
            return@withLock Result.success(emptyList())
        }

        // A request for another week or term invalidates the default-week shortcut,
        // even if navigation returns to the current tab within twenty seconds.
        lastDefaultDiarySyncAt = 0L
        // A complete menu may belong to last year. Check on cold start and refresh,
        // without adding a menu request every time the user pages through the diary.
        val refreshMenu = cachedQuarters.size != 4 || cachedQuarters.count { it.isCurrent } != 1 ||
            (quarterId == null && weekDate == null && (force || _currentWeek.value == null))
        val activeQuarters = if (refreshMenu) {
            val result = remoteDataSource.getDiaryContainer(subdomain, pupilId)
            val error = result.exceptionOrNull()
            if (error is CancellationException) throw error
            if (error != null && (cachedQuarters.isEmpty() || error is CaptchaRequiredException ||
                    error is SessionExpiredException || error is NotAuthenticatedException)) {
                return@withLock Result.failure(error)
            }
            val menu = result.getOrNull()
            if (menu?.pupilId != null && menu.pupilId != pupilId) {
                return@withLock Result.failure(IOException("Diary menu belongs to another pupil"))
            }
            menu?.resolveTabs(pupilId, cachedQuarters) ?: cachedQuarters
        } else cachedQuarters

        val effectiveQuarterId = quarterId?.let { resolveQuarterId(it, activeQuarters) }
            ?: activeQuarters.find { it.isCurrent }?.id ?: activeQuarters.firstOrNull()?.id
        if (effectiveQuarterId == null || activeQuarters.none { it.id == effectiveQuarterId }) {
            return@withLock Result.failure(IOException("Requested quarter is missing from the diary menu"))
        }

        val existingGradedLessons = diaryDao.getAllGradedLessons(effectiveQuarterId)
        val existingGradeKeys = existingGradedLessons.mapNotNull { entity ->
            val token = entity.mark?.takeIf { it.isNotBlank() } ?: entity.grade?.toString() ?: return@mapNotNull null
            val idx = NewMarkKeyBuilder.extractLessonIndex(entity.id, entity.dayId, entity.number)
            NewMarkKeyBuilder.forLesson(
                dayId = entity.dayId,
                lessonIndex = idx,
                lessonNumber = entity.number,
                subject = entity.subject,
                markToken = token
            )
        }.toSet()

        val week = fetchDiaryWeek(subdomain, pupilId, effectiveQuarterId, weekDate)
            .getOrElse { return@withLock Result.failure(it) }

        val currentWeekKey = extractCanonicalWeekKey(week, weekDate)
        val newMarkEvents = mutableListOf<NewMarkEvent>()
        // At the start of a quarter the cache holds weeks but no grades yet, so
        // existingGradeKeys is empty — the first real marks must still notify. Only a
        // quarter with no cached weeks at all (initial bulk load) stays silent.
        val hadCachedWeeks = diaryDao.getLoadedWeekIds(effectiveQuarterId).isNotEmpty()
        val previousTerm = cachedQuarters.firstOrNull { it.isCurrent }
        val newSchoolYear = previousTerm != null && activeQuarters.none { it.id == previousTerm.id }
        suspend fun commitWeek() = database.withTransaction {
            // Only switch the menu when the matching week is available. Keep older
            // lessons intact and never publish an intermediate set of zero or eight tabs.
            if (activeQuarters != cachedQuarters) {
                diaryDao.clearQuarterTabs(pupilId)
                diaryDao.insertQuarters(activeQuarters)
            }
            // Report-card columns are positional and carry no school year. Old
            // weekly lessons remain in Room under their original quarter ids.
            if (newSchoolYear) termMarkDao.clearTermMarks(pupilId)
            saveWeekData(
                effectiveQuarterId, currentWeekKey, week, subdomain, existingGradeKeys, newMarkEvents,
                reportNewMarks = existingGradeKeys.isNotEmpty() || hadCachedWeeks
            )
        }
        val discoveredGradeKeys = if (newSchoolYear) {
            // Finish any in-flight report request before retiring the previous year.
            backgroundTermMarksJob?.cancel()
            termMarksMutex.withLock { commitWeek().also { lastTermMarksSyncAt = 0L } }
        } else commitWeek()
        _currentWeek.value = LoadedWeek(effectiveQuarterId, currentWeekKey, week)
        if (discoveredGradeKeys.isNotEmpty()) sessionStorage.addUnseenNewMarkKeys(discoveredGradeKeys)
        // Prefetch must not re-report marks discovered while saving the current week.
        val knownGradeKeysForPrefetch = existingGradeKeys + discoveredGradeKeys

        recalculateSummaries(pupilId, effectiveQuarterId)

        if (weekDate == null) {
            backgroundPrefetchJob?.cancel()
            prefetchGeneration.incrementAndGet()
            backgroundPrefetchJob = repoScope.launch {
                // The flag is raised inside the job: a coroutine cancelled before its first
                // suspension point never enters try/finally, so raising it outside would leak
                // a permanent "loading" state.
                _isPrefetchingWeeks.value = true
                try {
                    if (!sessionStorage.isLoggedIn()) return@launch
                    if (sessionStorage.getClassName().isNullOrBlank()) {
                        refreshProfile()
                    }
                    val today = LocalDate.now()
                    val hasFutureDayInCurrentWeek = week.days.any { day ->
                        val date = day.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        date != null && date.isAfter(today) && day.lessons.isNotEmpty()
                    }
                    val nextDate = week.nextWeekDate
                    if (!hasFutureDayInCurrentWeek && nextDate != null) {
                        delay(300)
                        if (!sessionStorage.isLoggedIn()) return@launch
                        fetchDiaryWeek(subdomain, pupilId, effectiveQuarterId, nextDate).onSuccess { nextWeek ->
                            val nextKey = extractCanonicalWeekKey(nextWeek, nextDate)
                            syncMutex.withLock {
                                if (!sessionStorage.isLoggedIn()) return@withLock
                                val newKeys = saveWeekData(effectiveQuarterId, nextKey, nextWeek, subdomain, knownGradeKeysForPrefetch, mutableListOf())
                                if (newKeys.isNotEmpty()) sessionStorage.addUnseenNewMarkKeys(newKeys)
                                recalculateSummaries(pupilId, effectiveQuarterId)
                            }
                        }
                    }
                    syncPastWeeksOfQuarter(
                        subdomain = subdomain,
                        pupilId = pupilId,
                        quarterId = effectiveQuarterId,
                        initialPrevDate = week.prevWeekDate,
                        currentCanonicalKey = currentWeekKey,
                        holdLockPerWeek = true
                    )
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                } finally {
                    _isPrefetchingWeeks.value = false
                }
            }
        }

        backgroundTermMarksJob?.cancel()
        backgroundTermMarksJob = repoScope.launch {
            runCatching {
                if (sessionStorage.isLoggedIn()) {
                    syncTermMarks()
                }
            }
        }

        if (isDefaultCurrentTarget) {
            lastDefaultDiarySyncAt = System.currentTimeMillis()
        }
        sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())
        sessionStorage.clearVerificationPause()
        return@withLock Result.success(newMarkEvents)
    }

    private suspend fun syncDemoDiaryLocked(
        quarterId: String?,
        force: Boolean,
        weekDate: LocalDate?
    ): Result<List<NewMarkEvent>> {
        val pupilId = sessionStorage.getPupilId() ?: DemoSchoolData.DEMO_PUPIL_ID
        val subdomain = sessionStorage.getSubdomain() ?: DemoSchoolData.DEMO_SUBDOMAIN

        val today = LocalDate.now()
        val cachedQuarters = DemoSchoolData.quarters(today).map {
            QuarterEntity(it.id, pupilId, it.label, it.isCurrent)
        }
        if (diaryDao.getQuarters(pupilId).firstOrNull() != cachedQuarters) {
            diaryDao.insertQuarters(cachedQuarters)
            lastDefaultDiarySyncAt = 0L
        }

        val targetQuarter = if (quarterId != null) {
            cachedQuarters.find { it.id == quarterId }
        } else {
            cachedQuarters.find { it.isCurrent } ?: cachedQuarters.firstOrNull()
        }
        val effectiveQuarterId = targetQuarter?.id ?: quarterId ?: cachedQuarters.firstOrNull()?.id ?: "demo_q2"

        val now = System.currentTimeMillis()
        val isDefaultCurrentTarget = weekDate == null && (quarterId == null || targetQuarter?.isCurrent == true)
        if (!force && isDefaultCurrentTarget &&
            _currentWeek.value != null && now - lastDefaultDiarySyncAt < 20_000L
        ) {
            return Result.success(emptyList())
        }

        lastDefaultDiarySyncAt = 0L
        if (weekDate != null) {
            delay(320)
            val week = DemoSchoolData.getWeekForDate(effectiveQuarterId, weekDate, today)
            val weekKey = extractCanonicalWeekKey(week, weekDate)
            saveWeekData(
                quarterId = effectiveQuarterId,
                weekKey = weekKey,
                week = week,
                subdomain = subdomain,
                existingGradeKeys = emptySet(),
                newMarkEvents = mutableListOf()
            )
            _currentWeek.value = LoadedWeek(effectiveQuarterId, weekKey, week)
            recalculateSummaries(pupilId, effectiveQuarterId)
            sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())
            return Result.success(emptyList())
        }

        val weeks = DemoSchoolData.getWeeksForQuarter(effectiveQuarterId, today)
        val firstWeek = weeks.first()
        val firstKey = extractCanonicalWeekKey(firstWeek, firstWeek.weekDate)
        saveWeekData(
            quarterId = effectiveQuarterId,
            weekKey = firstKey,
            week = firstWeek,
            subdomain = subdomain,
            existingGradeKeys = emptySet(),
            newMarkEvents = mutableListOf()
        )
        _currentWeek.value = LoadedWeek(effectiveQuarterId, firstKey, firstWeek)
        recalculateSummaries(pupilId, effectiveQuarterId)

        backgroundPrefetchJob?.cancel()
        prefetchGeneration.incrementAndGet()
        backgroundPrefetchJob = repoScope.launch {
            _isPrefetchingWeeks.value = true
            try {
                for (pastWeek in weeks.drop(1)) {
                    delay(1100)
                    if (!sessionStorage.isLoggedIn() || !sessionStorage.isDemoMode()) return@launch
                    val weekKey = extractCanonicalWeekKey(pastWeek, pastWeek.weekDate)
                    syncMutex.withLock {
                        if (!sessionStorage.isLoggedIn() || !sessionStorage.isDemoMode()) return@withLock
                        saveWeekData(
                            quarterId = effectiveQuarterId,
                            weekKey = weekKey,
                            week = pastWeek,
                            subdomain = subdomain,
                            existingGradeKeys = emptySet(),
                            newMarkEvents = mutableListOf()
                        )
                        recalculateSummaries(pupilId, effectiveQuarterId)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            } finally {
                _isPrefetchingWeeks.value = false
            }
        }

        backgroundTermMarksJob?.cancel()
        backgroundTermMarksJob = repoScope.launch {
            runCatching {
                if (sessionStorage.isLoggedIn() && sessionStorage.isDemoMode()) {
                    syncTermMarks()
                }
            }
        }

        if (isDefaultCurrentTarget) {
            lastDefaultDiarySyncAt = System.currentTimeMillis()
        }
        sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())
        return Result.success(emptyList())
    }

    private fun resolveQuarterId(requested: String, quarters: List<QuarterEntity>): String {
        // Before the menu loads the UI uses one-based positions as placeholders.
        if (quarters.any { it.id == requested }) return requested
        val position = requested.toIntOrNull()?.takeIf { it in 1..4 } ?: return requested
        return quarters.getOrNull(position - 1)?.id ?: requested
    }

    private fun extractCanonicalWeekKey(week: WeekEntry, weekDate: LocalDate?): String {
        if (week.weekDate != null) return week.weekDate.toString()
        val match = Regex("\\d{4}-\\d{2}-\\d{2}").find(week.weekId.orEmpty())
        if (match != null) return match.value
        if (weekDate != null) return weekDate.toString()
        return week.weekId?.takeIf { it.isNotBlank() } ?: "week_current"
    }

    private suspend fun saveWeekData(
        quarterId: String,
        weekKey: String,
        week: WeekEntry,
        subdomain: String,
        existingGradeKeys: Set<String>,
        newMarkEvents: MutableList<NewMarkEvent>,
        reportNewMarks: Boolean = existingGradeKeys.isNotEmpty()
    ): Set<String> {
        val canonicalKey = extractCanonicalWeekKey(week, runCatching { LocalDate.parse(weekKey) }.getOrNull())
        val keysToDelete = setOf(canonicalKey, weekKey).filter { it.isNotBlank() }

        val dayEntities = mutableListOf<DayEntryEntity>()
        val lessonEntities = mutableListOf<LessonEntity>()
        val newlyDiscoveredKeys = mutableListOf<String>()
        // Keys discovered while saving this week are added immediately, so a repeated
        // lesson inside one week cannot be reported twice; callers merge the returned
        // set into their known-keys snapshot for subsequent weeks (e.g. prefetch).
        val knownGradeKeys = existingGradeKeys.toMutableSet()

        week.days.forEachIndexed { dayIdx, day ->
            val dayId = "${quarterId}_${canonicalKey}_$dayIdx"
            dayEntities.add(
                DayEntryEntity(
                    id = dayId,
                    quarterId = quarterId,
                    weekId = canonicalKey,
                    label = day.label,
                    orderIndex = dayIdx,
                    dateIso = day.dateIso
                )
            )

            day.lessons.forEachIndexed { lessonIdx, lesson ->
                val numStr = lesson.number?.toString() ?: "l$lessonIdx"
                val lessonId = "${dayId}_${numStr}_${lessonIdx}_${lesson.subject}"
                val absoluteLinks = lesson.homeworkLinks.map { link ->
                    if (link.startsWith("/")) "https://$subdomain.schools.by$link" else link
                }
                val entity = LessonEntity(
                    id = lessonId,
                    dayId = dayId,
                    quarterId = quarterId,
                    number = lesson.number,
                    subject = lesson.subject,
                    homework = lesson.homework,
                    homeworkLinksJoined = absoluteLinks.joinToString("\n"),
                    hasAttachment = lesson.hasAttachment,
                    grade = lesson.grade,
                    mark = lesson.mark,
                    looksLikeUpcomingTest = lesson.looksLikeUpcomingTest
                )
                lessonEntities.add(entity)

                val numeric = lesson.numericGrades
                if (numeric.isNotEmpty()) {
                    val markToken = lesson.mark ?: numeric.joinToString("/")
                    val key = NewMarkKeyBuilder.forLesson(
                        dayId = dayId,
                        lessonIndex = lessonIdx,
                        lessonNumber = lesson.number,
                        subject = lesson.subject,
                        markToken = markToken
                    )
                    if (reportNewMarks && knownGradeKeys.add(key)) {
                        newlyDiscoveredKeys.add(key)
                        newMarkEvents.add(
                            NewMarkEvent(
                                subject = lesson.subject,
                                grade = numeric.first(),
                                dayLabel = day.label,
                                dateIso = day.dateIso,
                                markDisplay = markToken
                            )
                        )
                    }
                }
            }
        }

        diaryDao.replaceWeekData(
            quarterId = quarterId,
            keysToDelete = keysToDelete,
            days = dayEntities,
            lessons = lessonEntities
        )
        return newlyDiscoveredKeys.toSet()
    }

    override suspend fun syncAllWeeksForQuarter(quarterId: String): Result<Unit> = syncMutex.withLock {
        val pupilId = sessionStorage.getPupilId()
            ?: return@withLock Result.failure(NotAuthenticatedException("Missing pupil id"))
        if (sessionStorage.isDemoMode()) {
            val subdomain = sessionStorage.getSubdomain() ?: DemoSchoolData.DEMO_SUBDOMAIN
            val cachedQuarters = diaryDao.getQuarters(pupilId).firstOrNull().orEmpty()
            val effectiveQuarterId = cachedQuarters.find { it.id == quarterId }?.id ?: quarterId
            val weeks = DemoSchoolData.getWeeksForQuarter(effectiveQuarterId)
            diaryDao.replaceQuarterWeeks(effectiveQuarterId, emptyList(), emptyList())
            weeks.forEach { week ->
                delay(350)
                val key = extractCanonicalWeekKey(week, week.weekDate)
                saveWeekData(effectiveQuarterId, key, week, subdomain, emptySet(), mutableListOf())
            }
            recalculateSummaries(pupilId, effectiveQuarterId)
            sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())
            return@withLock Result.success(Unit)
        }

        val subdomain = sessionStorage.getSubdomain()
            ?: return@withLock Result.failure(NotAuthenticatedException("Missing school subdomain"))

        val cachedQuarters = diaryDao.getQuarters(pupilId).firstOrNull().orEmpty()
        val effectiveQuarterId = resolveQuarterId(quarterId, cachedQuarters)

        val currentWeek = fetchDiaryWeek(subdomain, pupilId, effectiveQuarterId, null)
            .getOrElse { return@withLock Result.failure(it) }

        // Non-destructive: fetch the whole quarter first and only replace the cached
        // quarter after every week loaded successfully. A network failure midway
        // previously destroyed the cached quarter (cleared before syncing past weeks).
        val currentCanonicalKey = extractCanonicalWeekKey(currentWeek, null)
        val fetchedWeeks = mutableListOf(currentCanonicalKey to currentWeek)
        val visitedKeys = mutableSetOf(currentCanonicalKey)
        var prevDate = currentWeek.prevWeekDate
        while (prevDate != null) {
            if (fetchedWeeks.size >= 13) {
                return@withLock Result.failure(IOException("Too many weeks for one quarter"))
            }
            val requestedDate = prevDate
            delay(400)
            if (!sessionStorage.isLoggedIn()) {
                return@withLock Result.failure(NotAuthenticatedException("Session ended during sync"))
            }
            val pastWeek = fetchDiaryWeek(subdomain, pupilId, effectiveQuarterId, requestedDate)
                .getOrElse { return@withLock Result.failure(it) }
            val canonicalKey = extractCanonicalWeekKey(pastWeek, requestedDate)
            val nextPrev = pastWeek.prevWeekDate
            if (!visitedKeys.add(canonicalKey) || (nextPrev != null &&
                    (nextPrev >= requestedDate || (pastWeek.weekDate != null && nextPrev >= pastWeek.weekDate)))) {
                return@withLock Result.failure(IOException("Diary week navigation repeats"))
            }
            fetchedWeeks.add(canonicalKey to pastWeek)
            prevDate = nextPrev
        }

        // One transaction: cancellation or process death between the delete and
        // the inserts must not leave the cached quarter empty or half-written.
        // saveWeekData joins this transaction (Room @Transaction methods nest);
        // only callers that report new marks update preferences after commit. Summaries are
        // recalculated afterwards: recalculateSummaries reads through a Flow,
        // which must not run inside the transaction.
        database.withTransaction {
            diaryDao.replaceQuarterWeeks(effectiveQuarterId, emptyList(), emptyList())
            fetchedWeeks.forEach { (key, week) ->
                saveWeekData(effectiveQuarterId, key, week, subdomain, emptySet(), mutableListOf())
            }
        }
        recalculateSummaries(pupilId, effectiveQuarterId)
        sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())
        sessionStorage.clearVerificationPause()
        return@withLock Result.success(Unit)
    }

    private suspend fun syncPastWeeksOfQuarter(
        subdomain: String,
        pupilId: String,
        quarterId: String,
        initialPrevDate: LocalDate?,
        currentCanonicalKey: String? = null,
        holdLockPerWeek: Boolean = false
    ) {
        var prevDate = initialPrevDate
        val loadedWeekIds = diaryDao.getLoadedWeekIds(quarterId).toMutableSet()
        val visitedKeys = mutableSetOf<String>()
        if (currentCanonicalKey != null) visitedKeys.add(currentCanonicalKey)
        var safetyCounter = 0

        while (prevDate != null && safetyCounter < 12) {
            if (!sessionStorage.isLoggedIn()) return
            safetyCounter++
            val weekDateStr = prevDate.toString()
            if (!loadedWeekIds.contains(weekDateStr)) {
                delay(400)
                if (!sessionStorage.isLoggedIn()) return
                val result = fetchDiaryWeek(subdomain, pupilId, quarterId, prevDate)
                if (result.isSuccess) {
                    val pastWeek = result.getOrThrow()
                    val canonicalKey = extractCanonicalWeekKey(pastWeek, prevDate)

                    if (visitedKeys.contains(canonicalKey)) break

                    visitedKeys.add(canonicalKey)
                    loadedWeekIds.add(canonicalKey)
                    loadedWeekIds.add(weekDateStr)

                    if (holdLockPerWeek) {
                        syncMutex.withLock {
                            if (!sessionStorage.isLoggedIn()) return@withLock
                            saveWeekData(quarterId, canonicalKey, pastWeek, subdomain, emptySet(), mutableListOf())
                            recalculateSummaries(pupilId, quarterId)
                        }
                    } else {
                        saveWeekData(quarterId, canonicalKey, pastWeek, subdomain, emptySet(), mutableListOf())
                        recalculateSummaries(pupilId, quarterId)
                    }

                    val nextPrev = pastWeek.prevWeekDate
                    if (nextPrev == null || nextPrev >= prevDate || (pastWeek.weekDate != null && nextPrev >= pastWeek.weekDate)) {
                        break
                    }
                    prevDate = nextPrev
                } else {
                    break
                }
            } else {
                prevDate = prevDate.minusWeeks(1)
            }
        }
        if (holdLockPerWeek) {
            syncMutex.withLock {
                if (sessionStorage.isLoggedIn()) {
                    recalculateSummaries(pupilId, quarterId)
                }
            }
        } else {
            recalculateSummaries(pupilId, quarterId)
        }
    }

    private suspend fun recalculateSummaries(pupilId: String, quarterId: String) {
        diaryDao.cleanupOrphanLessons(quarterId)

        val allLessonsInQuarter = diaryDao.getAllLessonsForQuarter(quarterId).firstOrNull().orEmpty()
        val lessonsBySubject = allLessonsInQuarter.groupBy { it.subject }
        val summariesToInsert = mutableListOf<SubjectSummaryEntity>()

        for ((subject, lessons) in lessonsBySubject) {
            val rawTokens = mutableListOf<String>()
            val expandedGrades = mutableListOf<Int>()

            for (lesson in lessons) {
                val markStr = lesson.mark?.takeIf { it.isNotBlank() } ?: lesson.grade?.toString()
                if (markStr != null) {
                    val parsed = GradeForecastCalculator.parseMarkString(markStr)
                    if (parsed.isNotEmpty()) {
                        rawTokens.add(markStr)
                        expandedGrades.addAll(parsed)
                    }
                }
            }

            if (expandedGrades.isEmpty()) continue
            val forecast = GradeForecastCalculator.predict(expandedGrades)
            val avg = forecast?.average ?: 0.0
            val predicted = forecast?.roundedMark ?: 0
            val isAttested = forecast?.isAttested ?: false
            val neededForAttestation = forecast?.marksNeededForAttestation ?: GradeForecastCalculator.MIN_MARKS_FOR_ATTESTATION

            summariesToInsert.add(
                SubjectSummaryEntity(
                    id = "${pupilId}_${quarterId}_$subject",
                    pupilId = pupilId,
                    quarterId = quarterId,
                    subject = subject,
                    gradesCommaSeparated = expandedGrades.joinToString(","),
                    rawMarksJoined = rawTokens.joinToString("|"),
                    averageGrade = avg,
                    predictedGrade = predicted,
                    isAttested = isAttested,
                    marksNeededForAttestation = neededForAttestation
                )
            )
        }

        summaryDao.replaceSummariesForQuarter(pupilId, quarterId, summariesToInsert)
    }

    override suspend fun syncNews(): Result<Unit> = newsMutex.withLock {
        if (sessionStorage.isDemoMode()) {
            val newsEntities = DemoSchoolData.getNews().map {
                NewsEntity(
                    id = it.id,
                    title = it.title,
                    date = it.date,
                    snippet = it.snippet,
                    url = it.url,
                    fetchedAt = System.currentTimeMillis()
                )
            }
            newsDao.replaceAllNews(newsEntities)
            return@withLock Result.success(Unit)
        }
        val subdomain = sessionStorage.getSubdomain()
            ?: return@withLock Result.failure(NotAuthenticatedException("Missing school subdomain"))
        val newsResult = remoteDataSource.getSchoolNews(subdomain)
        if (newsResult.isFailure) {
            return@withLock Result.failure(
                newsResult.exceptionOrNull() ?: IOException("News request failed")
            )
        }

        val newsEntities = newsResult.getOrThrow().map {
            NewsEntity(
                id = it.id,
                title = it.title,
                date = it.date,
                snippet = it.snippet,
                url = it.url,
                fetchedAt = System.currentTimeMillis()
            )
        }
        newsDao.replaceAllNews(newsEntities)
        Result.success(Unit)
    }

    private fun LessonEntity.toDomain() = Lesson(
        number = number,
        subject = subject,
        homework = homework,
        homeworkLinks = parseStoredHomeworkLinks(homeworkLinksJoined),
        hasAttachment = hasAttachment,
        grade = grade ?: mark?.let { GradeForecastCalculator.parseMarkString(it).firstOrNull() },
        mark = mark,
        looksLikeUpcomingTest = looksLikeUpcomingTest
    )
}
