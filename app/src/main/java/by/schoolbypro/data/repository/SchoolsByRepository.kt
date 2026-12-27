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
import by.schoolbypro.data.model.PupilProfile
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.data.model.WeekEntry
import by.schoolbypro.data.network.AuthenticationException
import by.schoolbypro.data.network.CaptchaRequiredException
import by.schoolbypro.data.network.NotAuthenticatedException
import by.schoolbypro.data.network.PersistentCookieJar
import by.schoolbypro.data.network.SchoolsByRemoteDataSource
import by.schoolbypro.data.network.SessionExpiredException
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.data.security.matchesAccount
import by.schoolbypro.domain.NonGradedSubjects
import by.schoolbypro.domain.model.DayWithLessons
import by.schoolbypro.domain.model.NewMarkEvent
import by.schoolbypro.domain.model.NewMarkKeyBuilder
import by.schoolbypro.domain.model.SubjectSummary
import by.schoolbypro.forecast.GradeForecastCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Week metadata and the exact Room keys it describes, published together after a successful write. */
data class LoadedWeek(val quarterId: String, val key: String, val entry: WeekEntry)

internal class EmptyNewsResponseException : IOException("No recognizable articles in the news response")

/** Requests within one sign-in share locks. A slow response cannot stall a later sign-in. */
class SyncSession internal constructor(internal val active: Boolean) {
    internal val diaryMutex = Mutex()
    internal val termMarksMutex = Mutex()
    internal val newsMutex = Mutex()

    // Each timestamp is protected by the corresponding mutex above.
    internal var lastDefaultDiarySyncAt = 0L
    internal var lastTermMarksSyncAt = 0L
}

interface SchoolsByRepository {
    val activeSession: SyncSession?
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
        weekDate: LocalDate? = null,
        expectedSession: SyncSession? = null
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
    private val prefetchLock = Any()
    private var backgroundPrefetchJob: Job? = null
    private var backgroundTermMarksJob: Job? = null

    // Identity changes even when the same pupil signs back in. Keep requests
    // disabled while the previous account is being cleared and the new one saved.
    private val sessionLock = Any()
    // Serialize logout cleanup and new account seeding, never network requests.
    private val accountMutex = Mutex()
    @Volatile private var session = SyncSession(active = true)
    override val activeSession: SyncSession? get() = session.takeIf { it.active && sessionStorage.isLoggedIn() }

    private fun invalidateRequests(): SyncSession = synchronized(sessionLock) {
        val inactive = SyncSession(active = false)
        session = inactive
        cancelActiveBackgroundWork()
        inactive
    }

    private fun requireCurrent(owner: SyncSession) {
        if (!owner.active || owner !== session) throw NotAuthenticatedException("Session ended during sync")
    }

    // Capture ownership before waiting for the mutex. Also discard stale errors:
    // an expired response from the old account must not sign the new one out.
    private suspend fun <T> withSession(
        mutex: (SyncSession) -> Mutex,
        owner: SyncSession = session,
        block: suspend (SyncSession) -> Result<T>
    ): Result<T> {
        return mutex(owner).withLock {
            try {
                requireCurrent(owner)
                if (!sessionStorage.isLoggedIn()) {
                    return@withLock Result.failure(NotAuthenticatedException("Not signed in"))
                }
                block(owner).also { requireCurrent(owner) }
            } catch (e: NotAuthenticatedException) {
                Result.failure(e)
            }
        }
    }

    // Only for short, non-suspending writes. Never hold this lock over network or Room calls.
    private fun publish(owner: SyncSession, write: () -> Unit) = synchronized(sessionLock) {
        requireCurrent(owner)
        write()
    }

    private suspend fun <T> writeForSession(owner: SyncSession, write: suspend () -> T): T =
        database.withTransaction {
            requireCurrent(owner)
            write().also { requireCurrent(owner) }
        }

    // A failed summary update must not consume new marks before a successful retry.
    private suspend fun <T> writeDiary(
        owner: SyncSession,
        pupilId: String,
        quarterId: String,
        write: suspend () -> T
    ): T = writeForSession(owner) {
        val result = write()
        recalculateSummaries(pupilId, quarterId)
        result
    }

    private val _currentWeek = MutableStateFlow<LoadedWeek?>(null)
    override val currentWeek: StateFlow<LoadedWeek?> = _currentWeek.asStateFlow()
    private val _isPrefetchingWeeks = MutableStateFlow(false)
    override val isPrefetchingWeeksFlow: StateFlow<Boolean> = _isPrefetchingWeeks.asStateFlow()
    override val completedHomeworkKeysFlow: StateFlow<Set<String>>
        get() = sessionStorage.completedHomeworkKeysFlow
    override val unseenNewMarkKeysFlow: StateFlow<Set<String>>
        get() = sessionStorage.unseenNewMarkKeysFlow

    override fun isUserLoggedIn(): Boolean = activeSession != null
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

    private fun requireSigningIn(signingIn: SyncSession) {
        if (session !== signingIn) throw NotAuthenticatedException("Sign-in interrupted")
    }

    private suspend fun replaceAccountData(signingIn: SyncSession, seed: suspend () -> Unit = {}) {
        accountMutex.withLock {
            requireSigningIn(signingIn)
            database.replaceAccountData {
                seed()
                requireSigningIn(signingIn)
            }
        }
    }

    override suspend fun login(username: String, password: String): Result<LoginResult> {
        val previous = session
        // Re-arm cookie intake before the portal login round-trip: logout/expiry
        // disarmed it so late responses from the previous session cannot resurrect
        // a session cookie, and the login response itself must be accepted.
        cookieJar.acceptCookiesForNewLogin()
        val loginResult = remoteDataSource.login(username, password).getOrElse { return Result.failure(it) }
        // A failed attempt must not cancel a pending logout wipe. A successful
        // response also loses ownership if the user switched away mid-request.
        val signingIn = synchronized(sessionLock) {
            if (session !== previous) return Result.failure(NotAuthenticatedException("Sign-in interrupted"))
            // A profile page alone is insufficient: without a session the next
            // request would fail after we had already erased the local diary.
            if (sessionStorage.getSessionCookie().isNullOrBlank()) {
                return Result.failure(AuthenticationException("Login did not establish a session"))
            }
            invalidateRequests()
        }
        // A previous logout may have been interrupted before its async wipe.
        // Only a re-login after expiry with the same school and pupil keeps Room.
        val changed = !sessionStorage.matchesAccount(loginResult.subdomain, loginResult.pupilId)
        if (changed) replaceAccountData(signingIn)
        synchronized(sessionLock) {
            requireSigningIn(signingIn)
            if (changed) {
                _currentWeek.value = null
                sessionStorage.clearUnseenNewMarkKeys()
                sessionStorage.clearCompletedHomework()
                sessionStorage.setLastSyncTimestamp(0L)
            }
            sessionStorage.clearVerificationPause()
            sessionStorage.setDemoMode(false)
            sessionStorage.saveSession(
                subdomain = loginResult.subdomain,
                pupilId = loginResult.pupilId,
                pupilName = loginResult.pupilName,
                schoolName = loginResult.schoolName,
                sessionCookie = sessionStorage.getSessionCookie(),
                csrfToken = sessionStorage.getCsrfToken()
            )
            sessionStorage.saveProfileDetails(loginResult.pupilName, loginResult.schoolName, loginResult.className)
            session = SyncSession(active = true)
        }
        return Result.success(loginResult)
    }

    override suspend fun enterDemoMode(): Result<LoginResult> {
        val signingIn = invalidateRequests()
        val loginResult = DemoSchoolData.loginResult()
        val today = LocalDate.now()
        val quarters = DemoSchoolData.quarters(today)
        val activeQuarterId = quarters.firstOrNull { it.isCurrent }?.id ?: quarters.first().id
        val firstWeek = DemoSchoolData.getWeeksForQuarter(activeQuarterId, today).first()
        val weekKey = extractCanonicalWeekKey(firstWeek, firstWeek.weekDate)
        replaceAccountData(signingIn) {
            diaryDao.insertQuarters(quarters.map { QuarterEntity(it.id, loginResult.pupilId, it.label, it.isCurrent) })
            saveWeekData(activeQuarterId, weekKey, firstWeek, loginResult.subdomain, emptySet(), mutableListOf())
            recalculateSummaries(loginResult.pupilId, activeQuarterId)
        }
        // Do not discard the previous profile or expose demo mode until Room commits.
        synchronized(sessionLock) {
            requireSigningIn(signingIn)
            cookieJar.clear()
            sessionStorage.saveSession(
                loginResult.subdomain, loginResult.pupilId, loginResult.pupilName, loginResult.schoolName,
                sessionCookie = null, csrfToken = null
            )
            sessionStorage.saveProfileDetails(loginResult.pupilName, loginResult.schoolName, loginResult.className)
            sessionStorage.setDemoMode(true)
            _currentWeek.value = LoadedWeek(activeQuarterId, weekKey, firstWeek)
            sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())
            session = SyncSession(active = true)
        }

        return Result.success(loginResult)
    }

    override suspend fun refreshProfile(): Result<Unit> = refreshProfile(session)

    private suspend fun refreshProfile(owner: SyncSession): Result<Unit> {
        if (owner !== activeSession) return Result.failure(NotAuthenticatedException("Not signed in"))
        val subdomain = sessionStorage.getSubdomain() ?: return Result.failure(NotAuthenticatedException("Missing school subdomain"))
        val pupilId = sessionStorage.getPupilId() ?: return Result.failure(NotAuthenticatedException("Missing pupil id"))
        val result = if (sessionStorage.isDemoMode()) {
            val demo = DemoSchoolData.loginResult()
            Result.success(PupilProfile(demo.pupilName, demo.schoolName, demo.className))
        } else remoteDataSource.getPupilProfile(subdomain, pupilId)
        synchronized(sessionLock) {
            if (session !== owner) return Result.success(Unit)
            result.onSuccess { profile ->
                sessionStorage.saveProfileDetails(profile.pupilName, profile.schoolName, profile.className)
            }
        }
        return result.map { Unit }
    }

    private fun replacePrefetch(next: Job?) {
        val previous = synchronized(prefetchLock) {
            val old = backgroundPrefetchJob
            backgroundPrefetchJob = next
            _isPrefetchingWeeks.value = next != null
            old
        }
        previous?.cancel()
    }

    private fun startWeekPrefetch(owner: SyncSession, fetch: suspend () -> Unit) = publish(owner) {
        val job = repoScope.launch(start = CoroutineStart.LAZY) {
            try {
                fetch()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // Optional history must not interrupt the already loaded week.
            }
        }
        replacePrefetch(job)
        // This also runs when cancelled before the coroutine starts. A late
        // completion from a replaced request must not hide its successor.
        job.invokeOnCompletion {
            synchronized(prefetchLock) {
                if (backgroundPrefetchJob === job) {
                    backgroundPrefetchJob = null
                    _isPrefetchingWeeks.value = false
                }
            }
        }
        job.start()
    }

    private fun cancelActiveBackgroundWork() {
        replacePrefetch(null)
        backgroundTermMarksJob?.cancel()
        backgroundTermMarksJob = null
    }

    override fun expireSession() {
        invalidateRequests()
        cookieJar.expire()
        sessionStorage.expireSession()
    }

    override fun logout() {
        val signedOut = invalidateRequests()
        _currentWeek.value = null
        // The cookie jar also clears the stored session and the profile.
        cookieJar.clear()
        // A fast re-login or demo entry cancels a pending wipe.
        repoScope.launch {
            accountMutex.withLock {
                if (session === signedOut) {
                    runCatching { database.clearAllTables() }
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
        val owner = activeSession ?: return Result.failure(NotAuthenticatedException("Not signed in"))
        if (sessionStorage.isDemoMode()) return Result.success(emptyList())
        val subdomain = sessionStorage.getSubdomain()
            ?: return Result.failure(NotAuthenticatedException("Not authenticated"))
        val result = remoteDataSource.getMessages(subdomain)
        return if (owner === activeSession) result else Result.failure(NotAuthenticatedException("Session ended"))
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

    override suspend fun syncTermMarks(): Result<Unit> = syncTermMarks(session)

    private suspend fun syncTermMarks(request: SyncSession): Result<Unit> = withSession(SyncSession::termMarksMutex, request) { owner ->
        val pupilId = sessionStorage.getPupilId() ?: return@withSession Result.failure(NotAuthenticatedException("Missing pupil id"))
        val items = if (sessionStorage.isDemoMode()) {
            DemoSchoolData.getTermMarks()
        } else {
            if (System.currentTimeMillis() - owner.lastTermMarksSyncAt < 15_000L) return@withSession Result.success(Unit)
            val subdomain = sessionStorage.getSubdomain()
                ?: return@withSession Result.failure(NotAuthenticatedException("Missing school subdomain"))
            remoteDataSource.getDiaryLastPage(subdomain, pupilId).getOrElse { return@withSession Result.failure(it) }
        }
        // A report card without grades still lists the subjects. Do not replace
        // a saved report or throttle retries for an unrecognized page.
        if (items.isEmpty()) return@withSession Result.failure(IOException("Report card has no subjects"))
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
        writeForSession(owner) { termMarkDao.replaceTermMarks(pupilId, entities) }
        owner.lastTermMarksSyncAt = System.currentTimeMillis()
        Result.success(Unit)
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
        // A redirect may return another week of the same quarter, even with a
        // valid-looking table. Compare calendar weeks, not just the first day:
        // the first actual lesson can be on a Tuesday after an August Monday.
        val dates = try {
            week.days.mapNotNull { it.dateIso?.let(LocalDate::parse) }
        } catch (e: DateTimeParseException) {
            return Result.failure(IOException("Invalid diary date", e))
        }
        val monday = (week.weekDate ?: dates.firstOrNull())?.with(DayOfWeek.MONDAY)
            ?: return Result.failure(IOException("Diary response has no identifiable week"))
        if ((weekDate != null && weekDate.with(DayOfWeek.MONDAY) != monday) ||
            dates.any { it.with(DayOfWeek.MONDAY) != monday }) {
            return Result.failure(IOException("Diary dates do not match the requested week"))
        }
        // Check even the first page, before a backward walk can replace the
        // quarter with a response that starts by following a forward link.
        val previous = week.prevWeekDate?.with(DayOfWeek.MONDAY)
        val next = week.nextWeekDate?.with(DayOfWeek.MONDAY)
        if ((previous != null && previous >= monday) || (next != null && next <= monday)) {
            return Result.failure(IOException("Invalid diary week navigation"))
        }
        return Result.success(week.copy(weekDate = monday, prevWeekDate = previous, nextWeekDate = next))
    }

    override suspend fun syncDiary(
        quarterId: String?,
        force: Boolean,
        weekDate: LocalDate?,
        expectedSession: SyncSession?
    ): Result<List<NewMarkEvent>> = withSession(SyncSession::diaryMutex, expectedSession ?: session) { owner ->
        if (sessionStorage.isDemoMode()) {
            return@withSession syncDemoDiaryLocked(owner, quarterId, force, weekDate)
        }

        val subdomain = sessionStorage.getSubdomain()
            ?: return@withSession Result.failure(NotAuthenticatedException("Missing school subdomain"))
        val pupilId = sessionStorage.getPupilId()
            ?: return@withSession Result.failure(NotAuthenticatedException("Missing pupil id"))

        val cachedQuarters = diaryDao.getQuarters(pupilId).firstOrNull().orEmpty()
        val targetQuarter = if (quarterId != null) {
            cachedQuarters.find { it.id == quarterId }
        } else {
            cachedQuarters.find { it.isCurrent } ?: cachedQuarters.firstOrNull()
        }

        val now = System.currentTimeMillis()
        val isDefaultCurrentTarget = weekDate == null && (quarterId == null || targetQuarter?.isCurrent == true)
        if (!force && isDefaultCurrentTarget &&
            _currentWeek.value != null && now - owner.lastDefaultDiarySyncAt < 20_000L
        ) {
            return@withSession Result.success(emptyList())
        }

        // A request for another week or term invalidates the default-week shortcut,
        // even if navigation returns to the current tab within twenty seconds.
        owner.lastDefaultDiarySyncAt = 0L
        requireCurrent(owner)
        // A complete menu may belong to last year. Check on cold start and refresh,
        // without adding a menu request every time the user pages through the diary.
        val refreshMenu = cachedQuarters.size != 4 || cachedQuarters.count { it.isCurrent } != 1 ||
            (quarterId == null && weekDate == null && (force || _currentWeek.value == null))
        val activeQuarters = if (refreshMenu) {
            val result = remoteDataSource.getDiaryContainer(subdomain, pupilId)
            requireCurrent(owner)
            val error = result.exceptionOrNull()
            if (error is CancellationException) throw error
            if (error != null && (cachedQuarters.isEmpty() || error is CaptchaRequiredException ||
                    error is SessionExpiredException || error is NotAuthenticatedException)) {
                return@withSession Result.failure(error)
            }
            val menu = result.getOrNull()
            if (menu?.pupilId != null && menu.pupilId != pupilId) {
                return@withSession Result.failure(IOException("Diary menu belongs to another pupil"))
            }
            menu?.resolveTabs(pupilId, cachedQuarters) ?: cachedQuarters
        } else cachedQuarters

        val effectiveQuarterId = quarterId?.let { resolveQuarterId(it, activeQuarters) }
            ?: activeQuarters.find { it.isCurrent }?.id ?: activeQuarters.firstOrNull()?.id
        if (effectiveQuarterId == null || activeQuarters.none { it.id == effectiveQuarterId }) {
            return@withSession Result.failure(IOException("Requested quarter is missing from the diary menu"))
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

        requireCurrent(owner)
        val week = fetchDiaryWeek(subdomain, pupilId, effectiveQuarterId, weekDate)
            .getOrElse { return@withSession Result.failure(it) }

        val currentWeekKey = extractCanonicalWeekKey(week, weekDate)
        val newMarkEvents = mutableListOf<NewMarkEvent>()
        // At the start of a quarter the cache holds weeks but no grades yet, so
        // existingGradeKeys is empty — the first real marks must still notify. Only a
        // quarter with no cached weeks at all (initial bulk load) stays silent.
        val hadCachedWeeks = diaryDao.getLoadedWeekIds(effectiveQuarterId).isNotEmpty()
        val previousTerm = cachedQuarters.firstOrNull { it.isCurrent }
        val newSchoolYear = previousTerm != null && activeQuarters.none { it.id == previousTerm.id }
        suspend fun commitWeek() = writeDiary(owner, pupilId, effectiveQuarterId) {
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
            publish(owner) { backgroundTermMarksJob?.cancel() }
            owner.termMarksMutex.withLock {
                val keys = commitWeek()
                owner.lastTermMarksSyncAt = 0L
                keys
            }
        } else commitWeek()
        publish(owner) {
            _currentWeek.value = LoadedWeek(effectiveQuarterId, currentWeekKey, week)
            if (discoveredGradeKeys.isNotEmpty()) sessionStorage.addUnseenNewMarkKeys(discoveredGradeKeys)
        }
        // Prefetch must not re-report marks discovered while saving the current week.
        val knownGradeKeysForPrefetch = existingGradeKeys + discoveredGradeKeys

        if (weekDate == null) {
            startWeekPrefetch(owner) {
                requireCurrent(owner)
                if (sessionStorage.getClassName().isNullOrBlank()) refreshProfile(owner)
                val today = LocalDate.now()
                val hasFutureDayInCurrentWeek = week.days.any { day ->
                    val date = day.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    date != null && date.isAfter(today) && day.lessons.isNotEmpty()
                }
                val nextDate = week.nextWeekDate
                if (!hasFutureDayInCurrentWeek && nextDate != null) {
                    delay(300)
                    requireCurrent(owner)
                    fetchDiaryWeek(subdomain, pupilId, effectiveQuarterId, nextDate).onSuccess { nextWeek ->
                        val nextKey = extractCanonicalWeekKey(nextWeek, nextDate)
                        owner.diaryMutex.withLock {
                            val newKeys = writeDiary(owner, pupilId, effectiveQuarterId) {
                                saveWeekData(effectiveQuarterId, nextKey, nextWeek, subdomain, knownGradeKeysForPrefetch, mutableListOf())
                            }
                            if (newKeys.isNotEmpty()) publish(owner) { sessionStorage.addUnseenNewMarkKeys(newKeys) }
                        }
                    }
                }
                week.prevWeekDate?.let { prevDate ->
                    syncPastWeeksOfQuarter(owner, subdomain, pupilId, effectiveQuarterId, prevDate)
                }
            }
        }

        publish(owner) {
            startTermMarksRefresh(owner)
            if (isDefaultCurrentTarget) owner.lastDefaultDiarySyncAt = System.currentTimeMillis()
            sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())
            sessionStorage.clearVerificationPause()
        }
        Result.success(newMarkEvents)
    }

    private fun startTermMarksRefresh(owner: SyncSession) {
        backgroundTermMarksJob?.cancel()
        backgroundTermMarksJob = repoScope.launch {
            runCatching { syncTermMarks(owner) }
        }
    }

    private suspend fun syncDemoDiaryLocked(
        owner: SyncSession,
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
        val menuChanged = diaryDao.getQuarters(pupilId).firstOrNull() != cachedQuarters

        val targetQuarter = if (quarterId != null) {
            cachedQuarters.find { it.id == quarterId }
        } else {
            cachedQuarters.find { it.isCurrent } ?: cachedQuarters.firstOrNull()
        }
        val effectiveQuarterId = targetQuarter?.id ?: quarterId ?: cachedQuarters.firstOrNull()?.id ?: "demo_q2"

        val now = System.currentTimeMillis()
        val isDefaultCurrentTarget = weekDate == null && (quarterId == null || targetQuarter?.isCurrent == true)
        if (!menuChanged && !force && isDefaultCurrentTarget &&
            _currentWeek.value != null && now - owner.lastDefaultDiarySyncAt < 20_000L
        ) {
            return Result.success(emptyList())
        }

        owner.lastDefaultDiarySyncAt = 0L
        val weeks = if (weekDate != null) {
            delay(320)
            requireCurrent(owner)
            listOf(DemoSchoolData.getWeekForDate(effectiveQuarterId, weekDate, today))
        } else {
            DemoSchoolData.getWeeksForQuarter(effectiveQuarterId, today)
        }
        val firstWeek = weeks.first()
        val firstKey = extractCanonicalWeekKey(firstWeek, weekDate)
        writeDiary(owner, pupilId, effectiveQuarterId) {
            if (menuChanged) diaryDao.insertQuarters(cachedQuarters)
            saveWeekData(effectiveQuarterId, firstKey, firstWeek, subdomain, emptySet(), mutableListOf())
        }
        publish(owner) {
            _currentWeek.value = LoadedWeek(effectiveQuarterId, firstKey, firstWeek)
            if (weekDate == null) startTermMarksRefresh(owner)
            if (isDefaultCurrentTarget) owner.lastDefaultDiarySyncAt = System.currentTimeMillis()
            sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())
        }
        if (weekDate == null) startWeekPrefetch(owner) {
            for (pastWeek in weeks.drop(1)) {
                delay(1100)
                val weekKey = extractCanonicalWeekKey(pastWeek, pastWeek.weekDate)
                owner.diaryMutex.withLock {
                    writeDiary(owner, pupilId, effectiveQuarterId) {
                        saveWeekData(effectiveQuarterId, weekKey, pastWeek, subdomain, emptySet(), mutableListOf())
                    }
                }
            }
        }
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

    override suspend fun syncAllWeeksForQuarter(quarterId: String): Result<Unit> = withSession(SyncSession::diaryMutex) { owner ->
        val pupilId = sessionStorage.getPupilId()
            ?: return@withSession Result.failure(NotAuthenticatedException("Missing pupil id"))
        if (sessionStorage.isDemoMode()) {
            val subdomain = sessionStorage.getSubdomain() ?: DemoSchoolData.DEMO_SUBDOMAIN
            val cachedQuarters = diaryDao.getQuarters(pupilId).firstOrNull().orEmpty()
            val effectiveQuarterId = resolveQuarterId(quarterId, cachedQuarters)
            val weeks = DemoSchoolData.getWeeksForQuarter(effectiveQuarterId).map { week ->
                extractCanonicalWeekKey(week, week.weekDate) to week
            }
            replaceQuarterData(owner, pupilId, effectiveQuarterId, subdomain, weeks)
            publish(owner) { sessionStorage.setLastSyncTimestamp(System.currentTimeMillis()) }
            return@withSession Result.success(Unit)
        }

        val subdomain = sessionStorage.getSubdomain()
            ?: return@withSession Result.failure(NotAuthenticatedException("Missing school subdomain"))

        val cachedQuarters = diaryDao.getQuarters(pupilId).firstOrNull().orEmpty()
        val effectiveQuarterId = resolveQuarterId(quarterId, cachedQuarters)

        requireCurrent(owner)
        val currentWeek = fetchDiaryWeek(subdomain, pupilId, effectiveQuarterId, null)
            .getOrElse { return@withSession Result.failure(it) }

        // Non-destructive: fetch the whole quarter first and only replace the cached
        // quarter after every week loaded successfully. A network failure midway
        // previously destroyed the cached quarter (cleared before syncing past weeks).
        val currentCanonicalKey = extractCanonicalWeekKey(currentWeek, null)
        val fetchedWeeks = mutableListOf(currentCanonicalKey to currentWeek)
        var prevDate = currentWeek.prevWeekDate
        while (prevDate != null) {
            if (fetchedWeeks.size >= 13) {
                return@withSession Result.failure(IOException("Too many weeks for one quarter"))
            }
            val requestedDate = prevDate
            delay(400)
            requireCurrent(owner)
            val pastWeek = fetchDiaryWeek(subdomain, pupilId, effectiveQuarterId, requestedDate)
                .getOrElse { return@withSession Result.failure(it) }
            val canonicalKey = extractCanonicalWeekKey(pastWeek, requestedDate)
            fetchedWeeks.add(canonicalKey to pastWeek)
            prevDate = pastWeek.prevWeekDate
        }

        replaceQuarterData(owner, pupilId, effectiveQuarterId, subdomain, fetchedWeeks)
        publish(owner) {
            sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())
            sessionStorage.clearVerificationPause()
        }
        Result.success(Unit)
    }

    // Calculate summaries once, after all weeks are written, before commit.
    private suspend fun replaceQuarterData(
        owner: SyncSession,
        pupilId: String,
        quarterId: String,
        subdomain: String,
        weeks: List<Pair<String, WeekEntry>>
    ) = writeDiary(owner, pupilId, quarterId) {
        diaryDao.replaceQuarterWeeks(quarterId, emptyList(), emptyList())
        weeks.forEach { (key, week) ->
            saveWeekData(quarterId, key, week, subdomain, emptySet(), mutableListOf())
        }
    }

    private suspend fun syncPastWeeksOfQuarter(
        owner: SyncSession,
        subdomain: String,
        pupilId: String,
        quarterId: String,
        initialPrevDate: LocalDate
    ) {
        var prevDate = initialPrevDate
        // fetchDiaryWeek validates both the requested Monday and the direction
        // of each link, so the walk always moves to a strictly earlier week.
        val loadedWeekIds = diaryDao.getLoadedWeekIds(quarterId).toSet()
        repeat(12) {
            requireCurrent(owner)
            if (prevDate.toString() in loadedWeekIds) {
                prevDate = prevDate.minusWeeks(1)
                return@repeat
            }
            delay(400)
            requireCurrent(owner)
            val pastWeek = fetchDiaryWeek(subdomain, pupilId, quarterId, prevDate).getOrNull() ?: return
            val canonicalKey = extractCanonicalWeekKey(pastWeek, prevDate)
            owner.diaryMutex.withLock {
                writeDiary(owner, pupilId, quarterId) {
                    saveWeekData(quarterId, canonicalKey, pastWeek, subdomain, emptySet(), mutableListOf())
                }
            }
            prevDate = pastWeek.prevWeekDate ?: return
        }
    }

    private suspend fun recalculateSummaries(pupilId: String, quarterId: String) {
        // A one-shot query sees the writes in the current Room transaction.
        val lessonsBySubject = diaryDao.getAllGradedLessons(quarterId).groupBy { it.subject }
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

    override suspend fun syncNews(): Result<Unit> = withSession(SyncSession::newsMutex) { owner ->
        val items = if (sessionStorage.isDemoMode()) {
            DemoSchoolData.getNews()
        } else {
            val subdomain = sessionStorage.getSubdomain()
                ?: return@withSession Result.failure(NotAuthenticatedException("Missing school subdomain"))
            remoteDataSource.getSchoolNews(subdomain).getOrElse { return@withSession Result.failure(it) }
        }
        val fetchedAt = System.currentTimeMillis()
        val news = items.filter { it.title.isNotBlank() || it.snippet.isNotBlank() }
            .distinctBy { it.id }
            .map { NewsEntity(it.id, it.title, it.date, it.snippet, it.url, fetchedAt) }
        // An empty page may be a school without announcements or an unrecognized
        // layout. Show the empty state on first use; keep a previous feed intact.
        if (news.isEmpty()) {
            return@withSession if (newsDao.hasNews()) Result.failure(EmptyNewsResponseException())
            else Result.success(Unit)
        }
        // News rows are shared. Check ownership inside the same transaction as
        // replacement, so an intervening account wipe always wins.
        writeForSession(owner) { newsDao.replaceAllNews(news) }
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
