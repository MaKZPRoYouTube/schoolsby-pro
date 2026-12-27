package by.schoolbypro.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import by.schoolbypro.data.db.AppDatabase
import by.schoolbypro.data.db.DayEntryEntity
import by.schoolbypro.data.db.QuarterEntity
import by.schoolbypro.data.model.DayEntry
import by.schoolbypro.data.model.DiaryContainer
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.LoginResult
import by.schoolbypro.data.model.MessageDialog
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.PupilProfile
import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.data.model.WeekEntry
import by.schoolbypro.data.network.PersistentCookieJar
import by.schoolbypro.data.network.SchoolsByRemoteDataSource
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.worker.DiarySyncWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepositorySyncTest {

    private lateinit var database: AppDatabase
    private lateinit var storage: FakeSessionStorage
    private lateinit var remote: FakeRemoteDataSource
    private lateinit var repository: SchoolsByRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        storage = FakeSessionStorage(subdomain = "gymn27minsk", pupilId = "1000001")
        remote = FakeRemoteDataSource()
        repository = SchoolsByRepositoryImpl(
            remoteDataSource = remote,
            database = database,
            sessionStorage = storage,
            cookieJar = PersistentCookieJar(storage)
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `only active non-demo accounts can use periodic sync`() {
        assertTrue(DiarySyncWorker.canSync(storage))
        storage.setDemoMode(true)
        assertTrue(!DiarySyncWorker.canSync(storage))
        storage.setDemoMode(false)
        storage.setAutoSyncEnabled(false)
        assertTrue(!DiarySyncWorker.canSync(storage))
        storage.setAutoSyncEnabled(true)
        storage.expireSession()
        assertTrue(!DiarySyncWorker.canSync(storage))
    }

    @Test
    fun `offline refresh keeps the cached diary and previous sync time`() = runTest {
        seedQuarter()
        seedCachedDay("2026-09-07")
        storage.setLastSyncTimestamp(1234L)
        remote.weekResults[null] = Result.failure(IOException("offline"))
        val result = repository.syncDiary(force = true)
        assertTrue(result.isFailure)
        val days = database.diaryDao().getAllDaysForQuarter("93").first()
        assertEquals(listOf("2026-09-07"), days.map { it.dateIso })
        assertEquals(1234L, storage.storedLastSync)
    }

    @Test
    fun expiredSessionKeepsAccountAndCachedData() = runTest {
        database.diaryDao().insertQuarters(
            listOf(QuarterEntity(id = "1", pupilId = "1000001", label = "1", isCurrent = true))
        )

        repository.expireSession()

        assertEquals("1000001", storage.getPupilId())
        assertTrue(!storage.isLoggedIn())
        assertTrue(database.diaryDao().getQuarters("1000001").first().isNotEmpty())
    }

    private fun loginResultFor(pupilId: String) = Result.success(
        LoginResult(
            subdomain = "gymn27minsk",
            pupilId = pupilId,
            pupilName = null,
            schoolName = null,
            className = null
        )
    )

    @Test
    fun `login after logout removes data left by the previous pupil`() = runTest {
        seedQuarter()
        seedCachedDay("2026-09-07")
        // Signed out, but the asynchronous wipe never ran: account gone, rows still there.
        storage.clearSession()
        remote.loginResult = loginResultFor("2000002")

        assertTrue(repository.login("user", "password").isSuccess)

        assertTrue(database.diaryDao().getAllDaysForQuarter("93").first().isEmpty())
        assertTrue(database.diaryDao().getQuarters("1000001").first().isEmpty())
    }

    @Test
    fun `same pupil signing in after session expiry keeps the cache`() = runTest {
        seedQuarter()
        seedCachedDay("2026-09-07")
        repository.expireSession()
        remote.loginResult = loginResultFor("1000001")

        assertTrue(repository.login("user", "password").isSuccess)

        assertTrue(database.diaryDao().getAllDaysForQuarter("93").first().isNotEmpty())
    }

    private fun week(
        weekDate: LocalDate,
        prevWeekDate: LocalDate?,
        quarterSuffix: String = "93"
    ): WeekEntry {
        val monday = weekDate
        return WeekEntry(
            weekId = "db_week_1000001_${quarterSuffix}_$monday",
            weekDate = monday,
            hasExtendedPackage = true,
            missedLessons = 0,
            missedUnexcused = 0,
            isSigned = false,
            prevWeekDate = prevWeekDate,
            nextWeekDate = monday.plusWeeks(1),
            days = listOf(
                DayEntry(
                    label = "Понедельник, ${monday.dayOfMonth}",
                    dateIso = monday.toString(),
                    lessons = listOf(
                        Lesson(
                            number = 1,
                            subject = "Математика",
                            homework = "№ 1",
                            homeworkLinks = emptyList(),
                            hasAttachment = false,
                            grade = 9,
                            mark = "9",
                            looksLikeUpcomingTest = false
                        )
                    )
                )
            )
        )
    }

    private suspend fun seedCachedDay(weekId: String) {
        database.diaryDao().insertDays(
            listOf(
                DayEntryEntity(
                    id = "93_${weekId}_0",
                    quarterId = "93",
                    weekId = weekId,
                    label = "Понедельник",
                    orderIndex = 0,
                    dateIso = weekId
                )
            )
        )
    }

    @Test
    fun `syncAllWeeks failure midway leaves cached quarter intact`() = runTest {
        seedCachedDay("2026-09-07")
        val current = week(LocalDate.of(2026, 9, 7), prevWeekDate = LocalDate.of(2026, 8, 31))
        remote.weekResults[null] = Result.success(current)
        remote.weekResults[LocalDate.of(2026, 8, 31)] =
            Result.failure(IOException("network down"))

        val result = repository.syncAllWeeksForQuarter("93")

        assertTrue(result.isFailure)
        val cached = database.diaryDao().getAllDaysForQuarter("93").first()
        assertEquals(listOf("2026-09-07"), cached.map { it.weekId }.distinct())
        assertEquals(0L, storage.storedLastSync)
    }

    @Test
    fun `syncAllWeeks success replaces quarter and stamps last sync`() = runTest {
        seedCachedDay("2026-08-24")
        val current = week(LocalDate.of(2026, 9, 7), prevWeekDate = LocalDate.of(2026, 8, 31))
        val past = week(LocalDate.of(2026, 8, 31), prevWeekDate = null)
        remote.weekResults[null] = Result.success(current)
        remote.weekResults[LocalDate.of(2026, 8, 31)] = Result.success(past)

        val result = repository.syncAllWeeksForQuarter("93")

        assertTrue(result.isSuccess)
        val weekIds = database.diaryDao().getAllDaysForQuarter("93").first()
            .map { it.weekId }.distinct().sorted()
        assertEquals(listOf("2026-08-31", "2026-09-07"), weekIds)
        assertTrue(storage.storedLastSync > 0L)
    }

    @Test
    fun `syncAllWeeks rejects current week from another quarter without touching cache`() = runTest {
        seedCachedDay("2026-09-07")
        val foreign = week(LocalDate.of(2026, 9, 7), prevWeekDate = null, quarterSuffix = "94")
        remote.weekResults[null] = Result.success(foreign)

        val result = repository.syncAllWeeksForQuarter("93")

        assertTrue(result.isFailure)
        val cached = database.diaryDao().getAllDaysForQuarter("93").first()
        assertEquals(listOf("2026-09-07"), cached.map { it.weekId }.distinct())
    }

    private suspend fun seedQuarter() {
        database.diaryDao().insertQuarters(
            listOf(QuarterEntity(id = "93", pupilId = "1000001", label = "1", isCurrent = true))
        )
    }

    @Test
    fun `syncDiary reports first marks when quarter already has cached weeks`() = runTest {
        seedQuarter()
        // Start-of-quarter cache: a stored week with no grades yet.
        seedCachedDay("2026-08-31")
        val current = week(LocalDate.of(2026, 9, 7), prevWeekDate = null).copy(nextWeekDate = null)
        remote.weekResults[null] = Result.success(current)

        val result = repository.syncDiary()

        assertTrue(result.isSuccess)
        val events = result.getOrThrow()
        assertEquals(1, events.size)
        assertEquals("Математика", events[0].subject)
        assertEquals("2026-09-07", events.single().dateIso)
        assertEquals("Понедельник, 7", events.single().dayLabel)
        assertEquals(1, storage.getUnseenNewMarkKeys().size)
    }

    @Test
    fun `syncDiary stays silent on initial bulk load without cached weeks`() = runTest {
        seedQuarter()
        val current = week(LocalDate.of(2026, 9, 7), prevWeekDate = null).copy(nextWeekDate = null)
        remote.weekResults[null] = Result.success(current)

        val result = repository.syncDiary()

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
        assertTrue(storage.getUnseenNewMarkKeys().isEmpty())
    }

    @Test
    fun `quick return to current week after paging does not reuse the previous week`() = runTest {
        seedQuarter()
        val monday = LocalDate.of(2026, 9, 14)
        val previous = monday.minusWeeks(1)
        remote.weekResults[null] = Result.success(week(monday, null).copy(nextWeekDate = null))
        remote.weekResults[previous] = Result.success(week(previous, null))
        repository.syncDiary().getOrThrow()
        assertEquals(monday, repository.currentWeek.value?.weekDate)
        repository.syncDiary(quarterId = "93", weekDate = previous).getOrThrow()
        assertEquals(previous, repository.currentWeek.value?.weekDate)
        repository.syncDiary(quarterId = "93").getOrThrow()
        assertEquals(monday, repository.currentWeek.value?.weekDate)
    }

    @Test
    fun `default week selection picks latest week not after current Monday`() = runTest {
        val dao = database.diaryDao()
        listOf("2026-08-31", "2026-09-07", "2026-09-14").forEach { seedCachedDay(it) }

        val atSep7 = dao.getDaysForQuarter("93", null, "2026-09-07").first()
        assertEquals(listOf("2026-09-07"), atSep7.map { it.weekId }.distinct())

        val atSep14 = dao.getDaysForQuarter("93", null, "2026-09-14").first()
        assertEquals(listOf("2026-09-14"), atSep14.map { it.weekId }.distinct())

        val beforeAll = dao.getDaysForQuarter("93", null, "2026-08-01").first()
        assertEquals(listOf("2026-08-31"), beforeAll.map { it.weekId }.distinct())

        val explicit = dao.getDaysForQuarter("93", "2026-08-31", "2026-09-07").first()
        assertEquals(listOf("2026-08-31"), explicit.map { it.weekId }.distinct())
    }

    private class FakeRemoteDataSource : SchoolsByRemoteDataSource {
        val weekResults = mutableMapOf<LocalDate?, Result<WeekEntry>>()

        var loginResult: Result<LoginResult> = Result.failure(IOException("unused"))

        override suspend fun login(username: String, password: String): Result<LoginResult> =
            loginResult

        override suspend fun getPupilProfile(subdomain: String, pupilId: String): Result<PupilProfile> =
            Result.failure(IOException("unused"))

        override suspend fun getDiaryContainer(subdomain: String, pupilId: String): Result<DiaryContainer> =
            Result.failure(IOException("unused"))

        override suspend fun getDiaryWeek(
            subdomain: String,
            pupilId: String,
            quarterId: String,
            weekDate: LocalDate?
        ): Result<WeekEntry> = weekResults[weekDate]
            ?: Result.failure(IOException("no fixture for weekDate=$weekDate"))

        override suspend fun getSchoolNews(subdomain: String): Result<List<NewsItem>> =
            Result.failure(IOException("unused"))

        override suspend fun getMessages(subdomain: String): Result<List<MessageDialog>> =
            Result.failure(IOException("unused"))

        override suspend fun getDiaryLastPage(
            subdomain: String,
            pupilId: String
        ): Result<List<TermMarkItem>> = Result.failure(IOException("unused"))
    }

    private class FakeSessionStorage(
        private var subdomain: String?,
        private var pupilId: String?
    ) : SessionStorage {
        var storedLastSync: Long = 0L
        private var pauseUntil: Long = 0L
        private var loggedIn = true
        private var demoMode = false

        private val _completed = MutableStateFlow<Set<String>>(emptySet())
        override val completedHomeworkKeysFlow: StateFlow<Set<String>> = _completed
        private val _unseen = MutableStateFlow<Set<String>>(emptySet())
        override val unseenNewMarkKeysFlow: StateFlow<Set<String>> = _unseen

        override fun saveSession(
            subdomain: String, pupilId: String, pupilName: String?, schoolName: String?,
            sessionCookie: String?, csrfToken: String?
        ) {
            this.subdomain = subdomain
            this.pupilId = pupilId
        }

        override fun saveCookies(sessionCookie: String?, csrfToken: String?) = Unit
        override fun saveProfileDetails(pupilName: String?, schoolName: String?, className: String?) = Unit
        override fun getSubdomain(): String? = subdomain
        override fun getPupilId(): String? = pupilId
        override fun getPupilName(): String? = null
        override fun getSchoolName(): String? = null
        override fun getClassName(): String? = null
        override fun getSessionCookie(): String? = null
        override fun getCsrfToken(): String? = null
        override fun hasSecureStorageError(): Boolean = false
        override fun isLoggedIn(): Boolean = loggedIn
        override fun setDemoMode(enabled: Boolean) { demoMode = enabled }
        override fun isDemoMode(): Boolean = demoMode
        override fun clearSession() {
            loggedIn = false
            pupilId = null
        }
        override fun expireSession() { loggedIn = false }
        override fun clearCompletedHomework() { _completed.value = emptySet() }
        private var autoSync = true
        override fun setAutoSyncEnabled(enabled: Boolean) { autoSync = enabled }
        override fun isAutoSyncEnabled(): Boolean = autoSync
        override fun setSyncIntervalMinutes(minutes: Int) = Unit
        override fun getSyncIntervalMinutes(): Int = 30
        override fun setLastSyncTimestamp(timestamp: Long) { storedLastSync = timestamp }
        override fun getLastSyncTimestamp(): Long = storedLastSync
        override fun setVerificationPauseUntil(timestamp: Long) { pauseUntil = timestamp }
        override fun getVerificationPauseUntil(): Long = pauseUntil
        override fun clearVerificationPause() { pauseUntil = 0L }
        override fun setThemeMode(mode: Int) = Unit
        override fun getThemeMode(): Int = 0
        override fun setAccentId(accentId: String) = Unit
        override fun getAccentId(): String = "AZURE"
        override fun setMarkStyleId(styleId: String) = Unit
        override fun getMarkStyleId(): String = "GLASS_SQUIRCLE"
        override fun setPowerSavingEnabled(enabled: Boolean) = Unit
        override fun isPowerSavingEnabled(): Boolean = false
        override fun setReduceTransparency(enabled: Boolean) = Unit
        override fun isReduceTransparencyEnabled(): Boolean = false
        override fun setIncreaseContrast(enabled: Boolean) = Unit
        override fun isIncreaseContrastEnabled(): Boolean = false
        override fun setGlassClarity(value: Float) = Unit
        override fun getGlassClarity(): Float = 0.5f
        override fun setLanguageCode(code: String) = Unit
        override fun getLanguageCode(): String = "ru"
        override fun getCompletedHomeworkKeys(): Set<String> = _completed.value
        override fun setHomeworkCompleted(lessonKey: String, completed: Boolean) = Unit
        override fun getUnseenNewMarkKeys(): Set<String> = _unseen.value
        override fun addUnseenNewMarkKeys(keys: Collection<String>) {
            _unseen.value = _unseen.value + keys
        }
        override fun clearUnseenNewMarkKeys() { _unseen.value = emptySet() }
        override fun removeUnseenNewMarkKey(key: String) {
            _unseen.value = _unseen.value - key
        }
        override fun hasAskedNotificationPermission(): Boolean = true
        override fun setNotificationPermissionAsked() = Unit
    }
}
