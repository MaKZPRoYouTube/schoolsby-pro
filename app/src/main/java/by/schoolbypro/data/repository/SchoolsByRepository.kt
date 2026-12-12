package by.schoolbypro.data.repository

import by.schoolbypro.data.db.AppDatabase
import by.schoolbypro.data.db.DayEntryEntity
import by.schoolbypro.data.db.LessonEntity
import by.schoolbypro.data.db.NewsEntity
import by.schoolbypro.data.db.QuarterEntity
import by.schoolbypro.data.db.SubjectSummaryEntity
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.LoginResult
import by.schoolbypro.data.model.MessageDialog
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.data.network.PersistentCookieJar
import by.schoolbypro.data.network.SchoolsByRemoteDataSource
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.domain.model.DayWithLessons
import by.schoolbypro.domain.model.NewMarkEvent
import by.schoolbypro.domain.model.SubjectSummary
import by.schoolbypro.forecast.GradeForecastCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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

interface SchoolsByRepository {
    fun isUserLoggedIn(): Boolean
    fun getStudentName(): String?
    fun getSchoolName(): String?
    fun getClassName(): String?
    fun getSubdomain(): String?
    fun getPupilId(): String?
    fun getLastSyncTimestamp(): Long

    suspend fun login(username: String, password: String): Result<LoginResult>
    suspend fun refreshProfile(): Result<Unit>
    fun logout()

    fun getQuarters(): Flow<List<QuarterTab>>
    fun getDaysWithLessons(quarterId: String, weekId: String? = null): Flow<List<DayWithLessons>>
    fun getAllDaysWithLessons(quarterId: String): Flow<List<DayWithLessons>>
    fun getSubjectSummaries(quarterId: String): Flow<List<SubjectSummary>>
    fun getUpcomingTests(quarterId: String): Flow<List<Lesson>>
    fun getNews(): Flow<List<NewsItem>>
    suspend fun getMessages(): Result<List<MessageDialog>>
    fun getTermMarks(): Flow<List<by.schoolbypro.data.model.TermMarkItem>>
    suspend fun syncTermMarks(): Result<Unit>

    val currentWeek: StateFlow<by.schoolbypro.data.model.WeekEntry?>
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

    private val _currentWeek = MutableStateFlow<by.schoolbypro.data.model.WeekEntry?>(null)
    override val currentWeek: StateFlow<by.schoolbypro.data.model.WeekEntry?> = _currentWeek.asStateFlow()
    private val syncMutex = Mutex()
    private val termMarksMutex = Mutex()
    @Volatile
    private var lastDefaultDiarySyncAt: Long = 0L
    @Volatile
    private var lastTermMarksSyncAt: Long = 0L

    override fun isUserLoggedIn(): Boolean = sessionStorage.isLoggedIn()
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
        val result = remoteDataSource.login(username, password)
        result.onSuccess { loginResult ->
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

    override suspend fun refreshProfile(): Result<Unit> {
        val subdomain = sessionStorage.getSubdomain() ?: return Result.failure(IOException("Не указан поддомен"))
        val pupilId = sessionStorage.getPupilId() ?: return Result.failure(IOException("Не указан ID учащегося"))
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

    override fun logout() {
        lastDefaultDiarySyncAt = 0L
        lastTermMarksSyncAt = 0L
        _currentWeek.value = null
        sessionStorage.clearSession()
        cookieJar.clear()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                database.clearAllTables()
            } catch (ignored: Exception) {}
        }
    }

    companion object {
        val DEFAULT_QUARTERS = listOf(
            QuarterTab(id = "1", label = "1 четверть", isCurrent = true),
            QuarterTab(id = "2", label = "2 четверть", isCurrent = false),
            QuarterTab(id = "3", label = "3 четверть", isCurrent = false),
            QuarterTab(id = "4", label = "4 четверть", isCurrent = false)
        )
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

    override fun getDaysWithLessons(quarterId: String, weekId: String?): Flow<List<DayWithLessons>> {
        val targetWeekId = weekId?.takeIf { it.isNotBlank() }
        return diaryDao.getDaysForQuarter(quarterId, targetWeekId).flatMapLatest { dayEntities ->
            if (dayEntities.isEmpty()) {
                flowOf(emptyList())
            } else {
                val effectiveWeekId = targetWeekId ?: dayEntities.firstOrNull()?.weekId ?: ""
                val prefix = "${quarterId}_${effectiveWeekId}_%"
                diaryDao.getLessonsForDayPrefix(prefix).map { lessonEntities ->
                    val lessonsByDayId = lessonEntities.groupBy { it.dayId }
                    dayEntities.map { dayEntity ->
                        val domainLessons = lessonsByDayId[dayEntity.id].orEmpty().map { it.toDomain() }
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
                DayWithLessons(
                    dayId = dayEntity.id,
                    label = dayEntity.label,
                    lessons = lessonsByDayId[dayEntity.id].orEmpty().map { it.toDomain() },
                    dateIso = dayEntity.dateIso
                )
            }
        }
    }

    override fun getSubjectSummaries(quarterId: String): Flow<List<SubjectSummary>> {
        val pupilId = sessionStorage.getPupilId() ?: return flowOf(emptyList())
        return summaryDao.getSummaries(pupilId, quarterId).map { entities ->
            entities.map { entity ->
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
            entities.map { it.toDomain() }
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
            ?: return Result.failure(IOException("Не авторизован"))
        return remoteDataSource.getMessages(subdomain)
    }

    override fun getTermMarks(): Flow<List<by.schoolbypro.data.model.TermMarkItem>> {
        val pupilId = sessionStorage.getPupilId() ?: return flowOf(emptyList())
        return termMarkDao.getTermMarks(pupilId).map { entities ->
            entities.map {
                by.schoolbypro.data.model.TermMarkItem(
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
        val now = System.currentTimeMillis()
        if (now - lastTermMarksSyncAt < 15_000L) {
            return@withLock Result.success(Unit)
        }
        val subdomain = sessionStorage.getSubdomain() ?: return@withLock Result.failure(IOException("Не указан поддомен"))
        val pupilId = sessionStorage.getPupilId() ?: return@withLock Result.failure(IOException("Не указан ID учащегося"))

        val result = remoteDataSource.getDiaryLastPage(subdomain, pupilId)
        if (result.isSuccess) {
            lastTermMarksSyncAt = System.currentTimeMillis()
            val items = result.getOrThrow()
            if (items.isNotEmpty()) {
                val entities = items.map {
                    by.schoolbypro.data.db.TermMarkEntity(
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
                termMarkDao.clearTermMarks(pupilId)
                termMarkDao.insertTermMarks(entities)
            }
            return@withLock Result.success(Unit)
        }
        return@withLock Result.failure(result.exceptionOrNull() ?: IOException("Ошибка получения последней страницы"))
    }

    override suspend fun syncDiary(
        quarterId: String?,
        force: Boolean,
        weekDate: LocalDate?
    ): Result<List<NewMarkEvent>> = syncMutex.withLock {
        val subdomain = sessionStorage.getSubdomain()
            ?: return Result.failure(IOException("Не указан поддомен школы"))
        val pupilId = sessionStorage.getPupilId()
            ?: return Result.failure(IOException("Не указан ID учащегося"))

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

        val activeQuarters: List<QuarterTab>
        val resolvedQuarterId: String

        if (cachedQuarters.size < 4 || cachedQuarters.none { it.isCurrent } || (weekDate == null && quarterId == null && force)) {
            val containerResult = remoteDataSource.getDiaryContainer(subdomain, pupilId)
            if (containerResult.isSuccess && containerResult.getOrThrow().quarters.isNotEmpty()) {
                val container = containerResult.getOrThrow()
                activeQuarters = container.quarters
                val quarterEntities = container.quarters.map {
                    QuarterEntity(
                        id = it.id,
                        pupilId = pupilId,
                        label = it.label,
                        isCurrent = it.isCurrent
                    )
                }
                diaryDao.insertQuarters(quarterEntities)
                val target = if (quarterId != null) {
                    container.quarters.find { it.id == quarterId }
                } else {
                    container.quarters.find { it.isCurrent } ?: container.quarters.firstOrNull()
                }
                resolvedQuarterId = target?.id ?: quarterId ?: container.quarters.first().id
            } else {
                activeQuarters = cachedQuarters.map { QuarterTab(it.id, it.label, it.isCurrent) }
                resolvedQuarterId = targetQuarter?.id ?: quarterId ?: cachedQuarters.firstOrNull()?.id ?: "1"
            }
        } else {
            activeQuarters = cachedQuarters.map { QuarterTab(it.id, it.label, it.isCurrent) }
            resolvedQuarterId = targetQuarter?.id ?: quarterId ?: cachedQuarters.firstOrNull()?.id ?: "1"
        }

        val effectiveQuarterId = if (activeQuarters.isNotEmpty()) {
            when (resolvedQuarterId) {
                "1" -> activeQuarters.getOrNull(0)?.id ?: resolvedQuarterId
                "2" -> activeQuarters.getOrNull(1)?.id ?: resolvedQuarterId
                "3" -> activeQuarters.getOrNull(2)?.id ?: resolvedQuarterId
                "4" -> activeQuarters.getOrNull(3)?.id ?: resolvedQuarterId
                else -> resolvedQuarterId
            }
        } else {
            resolvedQuarterId
        }

        val existingGradedLessons = diaryDao.getAllGradedLessons(effectiveQuarterId)
        val existingGradeKeys = existingGradedLessons.map {
            "${it.dayId}_${it.number}_${it.subject}_${it.mark ?: it.grade}"
        }.toSet()

        val weekResult = remoteDataSource.getDiaryWeek(subdomain, pupilId, effectiveQuarterId, weekDate)
        if (weekResult.isFailure) {
            return Result.failure(weekResult.exceptionOrNull()!!)
        }

        val week = weekResult.getOrThrow()

        val weekBelongsToQuarter = week.weekId == null ||
            week.weekId.contains("_$effectiveQuarterId") ||
            (weekDate == null && targetQuarter?.isCurrent == true)
        if (!weekBelongsToQuarter) {
            if (weekDate == null) {
                val emptyWeek = by.schoolbypro.data.model.WeekEntry(
                    weekId = null,
                    weekDate = null,
                    hasExtendedPackage = week.hasExtendedPackage,
                    missedLessons = null,
                    missedUnexcused = null,
                    isSigned = false,
                    prevWeekDate = null,
                    nextWeekDate = null,
                    days = emptyList()
                )
                _currentWeek.value = emptyWeek
            }
            return Result.success(emptyList())
        }

        _currentWeek.value = week

        val currentWeekKey = extractCanonicalWeekKey(week, weekDate)
        val newMarkEvents = mutableListOf<NewMarkEvent>()
        saveWeekData(effectiveQuarterId, currentWeekKey, week, subdomain, existingGradeKeys, newMarkEvents)

        recalculateSummaries(pupilId, effectiveQuarterId)

        if (weekDate == null) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    // Refresh pupil class/school info if missing
                    if (sessionStorage.getClassName().isNullOrBlank()) {
                        refreshProfile()
                    }
                    // Also fetch next week gently if tomorrow / next school day isn't in current week
                    val today = LocalDate.now()
                    val hasFutureDayInCurrentWeek = week.days.any { day ->
                        val date = day.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        date != null && date.isAfter(today) && day.lessons.isNotEmpty()
                    }
                    val nextDate = week.nextWeekDate
                    if (!hasFutureDayInCurrentWeek && nextDate != null) {
                        delay(900)
                        val nextResult = remoteDataSource.getDiaryWeek(subdomain, pupilId, effectiveQuarterId, nextDate)
                        if (nextResult.isSuccess) {
                            val nextWeek = nextResult.getOrThrow()
                            if (nextWeek.weekId == null || nextWeek.weekId.contains("_$effectiveQuarterId")) {
                                val nextKey = extractCanonicalWeekKey(nextWeek, nextDate)
                                saveWeekData(effectiveQuarterId, nextKey, nextWeek, subdomain, existingGradeKeys, mutableListOf())
                            }
                        }
                    }
                    syncPastWeeksOfQuarter(subdomain, pupilId, effectiveQuarterId, week.prevWeekDate, currentWeekKey)
                } catch (ignored: Exception) {}
            }
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                syncTermMarks()
            } catch (ignored: Exception) {}
        }

        if (isDefaultCurrentTarget) {
            lastDefaultDiarySyncAt = System.currentTimeMillis()
        }
        sessionStorage.setLastSyncTimestamp(System.currentTimeMillis())
        return Result.success(newMarkEvents)
    }

    private fun extractCanonicalWeekKey(week: by.schoolbypro.data.model.WeekEntry, weekDate: LocalDate?): String {
        if (week.weekDate != null) return week.weekDate.toString()
        val match = Regex("\\d{4}-\\d{2}-\\d{2}").find(week.weekId.orEmpty())
        if (match != null) return match.value
        if (weekDate != null) return weekDate.toString()
        return week.weekId?.takeIf { it.isNotBlank() } ?: "week_current"
    }

    private suspend fun saveWeekData(
        quarterId: String,
        weekKey: String,
        week: by.schoolbypro.data.model.WeekEntry,
        subdomain: String,
        existingGradeKeys: Set<String>,
        newMarkEvents: MutableList<NewMarkEvent>
    ) {
        val canonicalKey = extractCanonicalWeekKey(week, runCatching { LocalDate.parse(weekKey) }.getOrNull())

        val keysToDelete = setOf(canonicalKey, weekKey).filter { it.isNotBlank() }
        for (k in keysToDelete) {
            diaryDao.deleteDaysForWeek(quarterId, k)
            diaryDao.deleteLessonsForWeek(quarterId, "${quarterId}_${k}_%")
        }

        val dayEntities = mutableListOf<DayEntryEntity>()
        val lessonEntities = mutableListOf<LessonEntity>()
        val newlyDiscoveredKeys = mutableListOf<String>()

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
                    homeworkLinksJoined = absoluteLinks.joinToString(","),
                    hasAttachment = lesson.hasAttachment,
                    grade = lesson.grade,
                    mark = lesson.mark,
                    looksLikeUpcomingTest = lesson.looksLikeUpcomingTest
                )
                lessonEntities.add(entity)

                val numeric = lesson.numericGrades
                if (numeric.isNotEmpty()) {
                    val markToken = lesson.mark ?: numeric.joinToString("/")
                    val key = "${dayId}_${lesson.number}_${lesson.subject}_$markToken"
                    if (existingGradeKeys.isNotEmpty() && !existingGradeKeys.contains(key)) {
                        newlyDiscoveredKeys.add(key)
                        newMarkEvents.add(
                            NewMarkEvent(
                                subject = lesson.subject,
                                grade = numeric.first(),
                                dayLabel = day.label,
                                markDisplay = markToken
                            )
                        )
                    }
                }
            }
        }

        if (newlyDiscoveredKeys.isNotEmpty()) {
            sessionStorage.addUnseenNewMarkKeys(newlyDiscoveredKeys)
        }

        diaryDao.insertDays(dayEntities)
        diaryDao.insertLessons(lessonEntities)
        diaryDao.cleanupOrphanLessons(quarterId)
    }

    override suspend fun syncAllWeeksForQuarter(quarterId: String): Result<Unit> {
        val subdomain = sessionStorage.getSubdomain() ?: return Result.failure(IOException("Не указан поддомен школы"))
        val pupilId = sessionStorage.getPupilId() ?: return Result.failure(IOException("Не указан ID учащегося"))

        val cachedQuarters = diaryDao.getQuarters(pupilId).firstOrNull().orEmpty()
        val effectiveQuarterId = if (cachedQuarters.isNotEmpty()) {
            when (quarterId) {
                "1" -> cachedQuarters.getOrNull(0)?.id ?: quarterId
                "2" -> cachedQuarters.getOrNull(1)?.id ?: quarterId
                "3" -> cachedQuarters.getOrNull(2)?.id ?: quarterId
                "4" -> cachedQuarters.getOrNull(3)?.id ?: quarterId
                else -> quarterId
            }
        } else {
            quarterId
        }

        val currentWeekResult = remoteDataSource.getDiaryWeek(subdomain, pupilId, effectiveQuarterId, null)
        if (currentWeekResult.isFailure) {
            return Result.failure(currentWeekResult.exceptionOrNull()!!)
        }
        val currentWeek = currentWeekResult.getOrThrow()

        diaryDao.clearDaysForQuarter(effectiveQuarterId)
        diaryDao.clearLessonsForQuarter(effectiveQuarterId)

        val currentCanonicalKey = extractCanonicalWeekKey(currentWeek, null)
        saveWeekData(effectiveQuarterId, currentCanonicalKey, currentWeek, subdomain, emptySet(), mutableListOf())

        syncPastWeeksOfQuarter(subdomain, pupilId, effectiveQuarterId, currentWeek.prevWeekDate, currentCanonicalKey)
        return Result.success(Unit)
    }

    private suspend fun syncPastWeeksOfQuarter(
        subdomain: String,
        pupilId: String,
        quarterId: String,
        initialPrevDate: LocalDate?,
        currentCanonicalKey: String? = null
    ) {
        var prevDate = initialPrevDate
        val loadedWeekIds = diaryDao.getLoadedWeekIds(quarterId).toMutableSet()
        val visitedKeys = mutableSetOf<String>()
        if (currentCanonicalKey != null) visitedKeys.add(currentCanonicalKey)
        var safetyCounter = 0

        while (prevDate != null && safetyCounter < 12) {
            safetyCounter++
            val weekDateStr = prevDate.toString()
            if (!loadedWeekIds.contains(weekDateStr)) {
                delay(1200)
                val result = remoteDataSource.getDiaryWeek(subdomain, pupilId, quarterId, prevDate)
                if (result.isSuccess) {
                    val pastWeek = result.getOrThrow()
                    val canonicalKey = extractCanonicalWeekKey(pastWeek, prevDate)

                    if (visitedKeys.contains(canonicalKey)) break
                    if (pastWeek.weekId != null && !pastWeek.weekId.contains("_$quarterId")) break
                    if (pastWeek.days.isEmpty()) break

                    visitedKeys.add(canonicalKey)
                    loadedWeekIds.add(canonicalKey)
                    loadedWeekIds.add(weekDateStr)

                    saveWeekData(quarterId, canonicalKey, pastWeek, subdomain, emptySet(), mutableListOf())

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
        recalculateSummaries(pupilId, quarterId)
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

        if (summariesToInsert.isNotEmpty()) {
            summaryDao.clearSummariesForQuarter(pupilId, quarterId)
            summaryDao.insertSummaries(summariesToInsert)
        }
    }

    override suspend fun syncNews(): Result<Unit> {
        val subdomain = sessionStorage.getSubdomain() ?: return Result.failure(IOException("Не указан поддомен"))
        val newsResult = remoteDataSource.getSchoolNews(subdomain)
        if (newsResult.isFailure) return Result.failure(newsResult.exceptionOrNull()!!)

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
        newsDao.insertNews(newsEntities)
        return Result.success(Unit)
    }

    private fun LessonEntity.toDomain() = Lesson(
        number = number,
        subject = subject,
        homework = homework,
        homeworkLinks = if (homeworkLinksJoined.isBlank()) emptyList() else homeworkLinksJoined.split(","),
        hasAttachment = hasAttachment,
        grade = grade ?: mark?.let { GradeForecastCalculator.parseMarkString(it).firstOrNull() },
        mark = mark,
        looksLikeUpcomingTest = looksLikeUpcomingTest
    )
}
