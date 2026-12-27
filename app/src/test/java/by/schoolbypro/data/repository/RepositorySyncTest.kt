package by.schoolbypro.data.repository

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import by.schoolbypro.data.db.AppDatabase
import by.schoolbypro.data.db.DayEntryEntity
import by.schoolbypro.data.db.QuarterEntity
import by.schoolbypro.data.db.TermMarkEntity
import by.schoolbypro.data.model.DayEntry
import by.schoolbypro.data.model.DiaryContainer
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.LoginResult
import by.schoolbypro.data.model.MessageDialog
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.PupilProfile
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.data.model.WeekEntry
import by.schoolbypro.data.network.PersistentCookieJar
import by.schoolbypro.data.network.SchoolsByRemoteDataSource
import by.schoolbypro.data.network.SessionExpiredException
import by.schoolbypro.data.parser.DiaryContainerParser
import by.schoolbypro.data.parser.DiaryWeekParser
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.ui.viewmodel.AnalyticsViewModel
import by.schoolbypro.ui.viewmodel.DiaryViewModel
import by.schoolbypro.worker.DiarySyncWorker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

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
        repository.expireSession()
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
    fun `a cancelled prefetch finishing late cannot hide the next refresh indicator`() = runTest(timeout = 15.seconds) {
        seedQuarter()
        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 9, 7), null).copy(nextWeekDate = null))
        val first = CompletableDeferred<Job>()
        val second = CompletableDeferred<Job>()
        val finishFirst = CompletableDeferred<Unit>()
        val finishSecond = CompletableDeferred<Unit>()
        remote.onProfileRequest = {
            val request = currentCoroutineContext().job
            if (first.complete(request)) {
                // Simulate a network call that returns after cancellation.
                withContext(NonCancellable) { finishFirst.await() }
            } else {
                second.complete(request)
                finishSecond.await()
            }
        }
        try {
            repository.syncDiary(force = true).getOrThrow()
            val oldJob = first.await()
            repository.syncDiary(force = true).getOrThrow()
            val newJob = second.await()
            finishFirst.complete(Unit)
            oldJob.join()
            assertTrue(oldJob.isCancelled)
            assertTrue(repository.isPrefetchingWeeksFlow.value)
            finishSecond.complete(Unit)
            newJob.join()
            assertFalse(repository.isPrefetchingWeeksFlow.value)
        } finally {
            finishFirst.complete(Unit)
            finishSecond.complete(Unit)
        }
    }

    @Test
    fun `prefetch ignores a repeated next week and still saves missing history`() = runTest(timeout = 15.seconds) {
        seedQuarter()
        val monday = LocalDate.of(2020, 9, 14)
        val previous = monday.minusWeeks(1)
        val current = week(monday, previous)
        val repeated = current.copy(days = listOf(DayEntry("Empty", emptyList(), monday.toString())))
        remote.weekResults[null] = Result.success(current)
        remote.weekResults[monday.plusWeeks(1)] = Result.success(repeated)
        remote.weekResults[previous] = Result.success(week(previous, null))
        val prefetch = CompletableDeferred<Job>()
        remote.onProfileRequest = { prefetch.complete(currentCoroutineContext().job) }

        repository.syncDiary(force = true).getOrThrow()
        prefetch.await().join()
        val days = repository.getAllDaysWithLessons("93").first()
        assertEquals(listOf(previous.toString(), monday.toString()), days.map { it.dateIso })
        assertEquals(listOf("9", "9"), days.map { it.lessons.single().mark })
        assertEquals(listOf(9, 9), repository.getSubjectSummaries("93").first().single().grades)
        assertTrue(storage.getUnseenNewMarkKeys().isEmpty())
    }

    @Test
    fun `prefetch cannot replace a cached week when the portal skips ahead`() = runTest(timeout = 15.seconds) {
        seedQuarter()
        val monday = LocalDate.of(2020, 9, 14)
        val skippedTo = monday.plusWeeks(2)
        seedCachedDay(skippedTo.toString())
        remote.weekResults[null] = Result.success(week(monday, null))
        remote.weekResults[monday.plusWeeks(1)] = Result.success(week(skippedTo, null))
        val prefetch = CompletableDeferred<Job>()
        remote.onProfileRequest = { prefetch.complete(currentCoroutineContext().job) }

        repository.syncDiary(force = true).getOrThrow()
        prefetch.await().join()
        val cached = repository.getDaysWithLessons("93", skippedTo.toString()).first().single()
        assertEquals("Понедельник", cached.label)
        assertTrue(cached.lessons.isEmpty())
        assertEquals(monday, repository.currentWeek.value?.entry?.weekDate)
        assertEquals(listOf(9), repository.getSubjectSummaries("93").first().single().grades)
    }

    @Test
    fun `a failed demo quarter refresh preserves the previous timetable`() = runTest {
        storage.setDemoMode(true)
        val quarter = "demo_q1"
        val day = DayEntryEntity("cached", quarter, "2026-09-07", "Понедельник", 0, "2026-09-07")
        database.diaryDao().insertDays(listOf(day))
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_demo BEFORE INSERT ON lessons BEGIN SELECT RAISE(ABORT, 'demo write error'); END"
        )
        val error = runCatching { repository.syncAllWeeksForQuarter(quarter).getOrThrow() }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("demo write error"))
        assertEquals(listOf(day), database.diaryDao().getAllDaysForQuarter(quarter).first())
        assertEquals(0L, storage.storedLastSync)
        database.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_demo")
        repository.syncAllWeeksForQuarter(quarter).getOrThrow()
        val saved = database.diaryDao().getAllDaysForQuarter(quarter).first()
        assertTrue(saved.isNotEmpty() && day !in saved)
        assertTrue(storage.storedLastSync > 0L)
    }

    @Test
    fun `refresh replaces last year's quarter tabs and subsequent sync keeps the new current term`() = runTest {
        val dao = database.diaryDao()
        dao.insertQuarters((93..96).map { QuarterEntity("$it", "1000001", "${it - 92}", it == 96) })
        val other = QuarterEntity("other", "2000002", "1", true)
        dao.insertQuarters(listOf(other))
        seedCachedDay("2026-05-18")
        val current = (97..100).map { QuarterTab("$it", "${it - 96}", it == 97) }
        remote.containerResult = Result.success(DiaryContainer("1000001", current))
        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 9, 7), null, "97").copy(nextWeekDate = null))

        repository.syncDiary(force = true).getOrThrow()
        assertEquals(current, repository.getQuarters().first())
        assertEquals(listOf(other), dao.getQuarters(other.pupilId).first())
        assertEquals("2026-05-18", dao.getAllDaysForQuarter("93").first().single().dateIso)
        remote.containerResult = Result.failure(IOException("offline"))
        repository.syncDiary(force = true).getOrThrow()
        assertEquals("97", remote.requestedQuarter)
        assertEquals(current, repository.getQuarters().first())
    }

    @Test
    fun `cold start updates a complete cache when the current quarter changes`() = runTest {
        val old = (93..96).map { QuarterEntity("$it", "1000001", "${it - 92}", it == 93) }
        database.diaryDao().insertQuarters(old)
        val next = old.map { QuarterTab(it.id, it.label, it.id == "94") }
        remote.containerResult = Result.success(DiaryContainer("1000001", next))
        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 11, 9), null, "94").copy(nextWeekDate = null))

        repository.syncDiary().getOrThrow()
        assertEquals("94", remote.requestedQuarter)
        assertEquals(next, repository.getQuarters().first())
        assertEquals("2026-11-09", repository.getDaysWithLessons("94").first().single().dateIso)
    }

    @Test
    fun `a new menu without its week cannot hide the last usable diary`() = runTest {
        seedQuarter()
        seedCachedDay("2026-05-18")
        val next = (97..100).map { QuarterTab("$it", "${it - 96}", it == 97) }
        remote.containerResult = Result.success(DiaryContainer("1000001", next))
        remote.weekResults[null] = Result.failure(IOException("offline"))
        assertTrue(repository.syncDiary(force = true).isFailure)
        assertEquals("97", remote.requestedQuarter)
        assertEquals("93", repository.getQuarters().first().single().id)

        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 9, 7), null, "98").copy(nextWeekDate = null))
        assertTrue(repository.syncDiary(force = true).isFailure)
        assertEquals("93", repository.getQuarters().first().single().id)
        assertEquals("2026-05-18", repository.getDaysWithLessons("93").first().single().dateIso)
        assertTrue(repository.getDaysWithLessons("97").first().isEmpty())
        assertEquals(0L, storage.storedLastSync)
    }

    @Test
    fun `missing menu uses existing ids without saving placeholder quarters`() = runTest {
        seedQuarter()
        remote.containerResult = Result.success(DiaryContainer("1000001", emptyList()))
        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 9, 7), null).copy(nextWeekDate = null))
        repository.syncDiary(force = true).getOrThrow()
        assertEquals("93", remote.requestedQuarter)
        assertEquals("93", repository.getQuarters().first().single().id)
    }

    @Test
    fun `partial mobile menu updates the current tab without shifting the year`() = runTest {
        val old = (93..96).map { QuarterEntity("$it", "1000001", "${it - 92}", it == 93) }
        database.diaryDao().insertQuarters(old)
        val menu = DiaryContainerParser.parse(
            """<a href="/pupil/1000001/dnevnik/quarter/94">2</a>""",
            "https://schools.by/m/pupil/1000001/dnevnik/quarter/95"
        )
        remote.containerResult = Result.success(menu)
        val january = week(LocalDate.of(2027, 1, 11), null, "95").copy(nextWeekDate = null)
        remote.weekResults[null] = Result.success(january)
        repository.syncDiary(force = true).getOrThrow()
        assertEquals(old.map { it.copy(isCurrent = it.id == "95") }, database.diaryDao().getQuarters("1000001").first())
    }

    @Test
    fun `a different pupil's tabs or week cannot replace the diary`() = runTest {
        seedQuarter()
        seedCachedDay("2026-09-07")
        val tabs = (93..96).map { QuarterTab("$it", "${it - 92}", it == 93) }
        remote.containerResult = Result.success(DiaryContainer("2000002", tabs))
        assertTrue(repository.syncDiary(force = true).isFailure)
        assertEquals(null, remote.requestedQuarter)

        remote.containerResult = Result.success(DiaryContainer("1000001", tabs))
        val foreign = week(LocalDate.of(2026, 9, 7), null).copy(weekId = "db_week_2000002_93_2026-09-07")
        remote.weekResults[null] = Result.success(foreign)
        assertTrue(repository.syncDiary(force = true).isFailure)
        assertEquals("93", repository.getQuarters().first().single().id)
        assertEquals("Понедельник", repository.getDaysWithLessons("93").first().single().label)
        assertEquals(0L, storage.storedLastSync)
    }

    @Test
    fun `a repeated or foreign week midway through the quarter leaves the entire cache intact`() = runTest {
        seedQuarter()
        seedCachedDay("2026-09-07")
        val monday = LocalDate.of(2026, 9, 14)
        val previous = monday.minusWeeks(1)
        val current = week(monday, previous)
        remote.weekResults[null] = Result.success(current)
        val invalidWeeks = listOf(
            current, week(previous, null, "92"), week(previous, previous), week(previous.minusWeeks(1), null)
        )
        for (invalid in invalidWeeks) {
            remote.weekResults[previous] = Result.success(invalid)
            assertTrue(repository.syncAllWeeksForQuarter("93").isFailure)
            assertEquals("Понедельник", repository.getAllDaysWithLessons("93").first().single().label)
            assertEquals(0L, storage.storedLastSync)
        }
    }

    @Test
    fun `a previous link pointing forward from the first page cannot replace the quarter`() = runTest {
        seedQuarter()
        seedCachedDay("2026-09-07")
        val monday = LocalDate.of(2026, 9, 14)
        val future = monday.plusWeeks(1)
        remote.weekResults[null] = Result.success(week(monday, future))
        remote.weekResults[future] = Result.success(week(future, null))
        assertTrue(repository.syncAllWeeksForQuarter("93").isFailure)
        assertEquals("2026-09-07", repository.getAllDaysWithLessons("93").first().single().dateIso)
        assertEquals(0L, storage.storedLastSync)
    }

    @Test
    fun `a next link into the displayed week cannot start a navigation loop`() = runTest {
        seedQuarter()
        val monday = LocalDate.of(2026, 9, 14)
        seedCachedDay(monday.toString())
        remote.weekResults[null] = Result.success(week(monday, null).copy(nextWeekDate = monday.plusDays(1)))
        assertTrue(repository.syncDiary().isFailure)
        assertEquals("Понедельник", repository.getAllDaysWithLessons("93").first().single().label)
        assertEquals(null, repository.currentWeek.value)
        assertEquals(0L, storage.storedLastSync)
    }

    @Test
    fun `a redirected week must not overwrite another date or replace the displayed week`() = runTest {
        seedQuarter()
        val monday = LocalDate.of(2026, 9, 14)
        val active = week(monday, null).copy(nextWeekDate = null)
        remote.weekResults[null] = Result.success(active)
        repository.syncDiary().getOrThrow()
        val loaded = repository.currentWeek.value
        storage.setLastSyncTimestamp(1234L)
        val previous = monday.minusWeeks(1)
        val repeated = active.copy(days = listOf(DayEntry("Повтор", emptyList(), monday.toString())))
        val inconsistent = listOf(
            repeated,
            repeated.copy(weekId = null, weekDate = null),
            week(previous, null).copy(days = repeated.days),
            week(previous, null).copy(days = week(previous, null).days + repeated.days),
            week(previous, null).copy(days = listOf(DayEntry("Сбой", emptyList(), "2026-09-31")))
        )
        for (response in inconsistent) {
            remote.weekResults[previous] = Result.success(response)
            assertTrue(repository.syncDiary("93", weekDate = previous).isFailure)
            assertEquals(loaded, repository.currentWeek.value)
            assertEquals("9", repository.getAllDaysWithLessons("93").first().single().lessons.single().mark)
            assertEquals(1234L, storage.storedLastSync)
        }
    }

    @Test
    fun `a page without any identifiable date cannot overwrite a known week`() = runTest {
        seedQuarter()
        val monday = LocalDate.of(2026, 9, 7)
        seedCachedDay(monday.toString())
        val page = DiaryWeekParser.parse("""
            <div class="db_days"><div class="db_day">
                <table class="db_table" id="placeholder"></table>
            </div></div>
        """.trimIndent())
        remote.weekResults[monday] = Result.success(page)
        remote.weekResults[null] = Result.success(page)
        assertTrue(repository.syncDiary("93", weekDate = monday).isFailure)
        assertTrue(repository.syncAllWeeksForQuarter("93").isFailure)
        assertEquals("Понедельник", repository.getAllDaysWithLessons("93").first().single().label)
        assertEquals(0L, storage.storedLastSync)
    }

    @Test
    fun `a valid week id around a placeholder table cannot erase saved lessons`() = runTest {
        seedQuarter()
        val monday = LocalDate.of(2026, 9, 7)
        remote.weekResults[null] = Result.success(week(monday, null).copy(nextWeekDate = null))
        repository.syncDiary().getOrThrow()
        val loaded = repository.currentWeek.value
        storage.setLastSyncTimestamp(1234L)
        val placeholder = DiaryWeekParser.parse("""
            <div class="db_week" id="db_week_1000001_93_2026-09-07">
                <div class="db_days"><div class="db_day">
                    <table class="db_table" id="placeholder"></table>
                </div></div>
            </div>
        """.trimIndent())
        remote.weekResults[null] = Result.success(placeholder)
        assertTrue(repository.syncDiary(force = true).isFailure)
        assertTrue(repository.syncAllWeeksForQuarter("93").isFailure)
        assertEquals(loaded, repository.currentWeek.value)
        assertEquals("9", repository.getAllDaysWithLessons("93").first().single().lessons.single().mark)
        assertEquals(1234L, storage.storedLastSync)
    }

    @Test
    fun `a partial school week can start on Tuesday when the requested Monday is in August`() = runTest {
        seedQuarter()
        val monday = LocalDate.of(2026, 8, 31)
        val day = DayEntry("Вторник", emptyList(), "2026-09-01")
        remote.weekResults[monday] = Result.success(week(monday, null).copy(days = listOf(day)))
        repository.syncDiary("93", weekDate = monday).getOrThrow()
        assertEquals("2026-09-01", repository.getDaysWithLessons("93", monday.toString()).first().single().dateIso)
    }

    @Test
    fun `the date of the first known day can identify a week without a portal id`() = runTest {
        seedQuarter()
        val monday = LocalDate.of(2026, 8, 31)
        val tuesday = DayEntry("Вторник", emptyList(), "2026-09-01")
        val partial = week(monday, null).copy(weekDate = null, weekId = null, days = listOf(tuesday), nextWeekDate = null)
        remote.weekResults[null] = Result.success(partial)
        repository.syncDiary().getOrThrow()
        assertEquals(monday, repository.currentWeek.value?.entry?.weekDate)
        assertEquals(tuesday.dateIso, repository.getDaysWithLessons("93", monday.toString()).first().single().dateIso)
    }

    @Test
    fun `a day with no lessons is still a valid diary response`() = runTest {
        seedQuarter()
        val monday = LocalDate.of(2026, 9, 7)
        val day = DayEntry("Понедельник", emptyList(), monday.toString())
        remote.weekResults[null] = Result.success(week(monday, null).copy(days = listOf(day), nextWeekDate = null))
        repository.syncDiary().getOrThrow()
        val saved = repository.getDaysWithLessons("93").first().single()
        assertEquals(monday.toString(), saved.dateIso)
        assertTrue(saved.lessons.isEmpty())
    }

    @Test
    fun `unrecognized successful response cannot erase a cached week or quarter`() = runTest {
        seedQuarter()
        seedCachedDay("2026-09-07")
        val emptyResponse = Result.success(DiaryWeekParser.parse("<html><body>Maintenance</body></html>"))
        val monday = LocalDate.of(2026, 9, 7)
        remote.weekResults[monday] = emptyResponse
        remote.weekResults[null] = emptyResponse
        assertTrue(repository.syncDiary("93", weekDate = monday).isFailure)
        assertTrue(repository.syncAllWeeksForQuarter("93").isFailure)
        remote.weekResults[null] = Result.success(week(monday.plusWeeks(1), monday))
        assertTrue(repository.syncAllWeeksForQuarter("93").isFailure)
        assertEquals("2026-09-07", repository.getDaysWithLessons("93").first().single().dateIso)
        assertEquals(null, repository.currentWeek.value)
        assertEquals(0L, storage.storedLastSync)
    }

    @Test
    fun `failed lesson insert rolls back the new menu and does not flag marks as unseen`() = runTest {
        seedQuarter()
        seedCachedDay("2026-09-07")
        val tabs = (93..96).map { QuarterTab("$it", "${it - 92}", it == 93) }
        remote.containerResult = Result.success(DiaryContainer("1000001", tabs))
        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 9, 7), null).copy(nextWeekDate = null))
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_lesson BEFORE INSERT ON lessons BEGIN SELECT RAISE(ABORT, 'write error'); END"
        )

        val error = runCatching { repository.syncDiary(force = true).getOrThrow() }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("write error"))
        assertEquals("93", repository.getQuarters().first().single().id)
        assertEquals("Понедельник", repository.getDaysWithLessons("93").first().single().label)
        assertTrue(storage.getUnseenNewMarkKeys().isEmpty())
        assertEquals(null, repository.currentWeek.value)
        assertEquals(0L, storage.storedLastSync)
    }

    @Test
    fun `an expired session when reading tabs is surfaced even with a cached menu`() = runTest {
        seedQuarter()
        remote.containerResult = Result.failure(SessionExpiredException())
        assertTrue(repository.syncDiary(force = true).exceptionOrNull() is SessionExpiredException)
        assertEquals(null, remote.requestedQuarter)
        assertEquals("93", repository.getQuarters().first().single().id)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `diary follows a new current term but keeps a manually selected term during background sync`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        fun setCurrent(id: String, date: String) {
            val menu = (93..96).map { QuarterTab("$it", "${it - 92}", "$it" == id) }
            remote.containerResult = Result.success(DiaryContainer("1000001", menu))
            remote.weekResults[null] = Result.success(week(LocalDate.parse(date), null, id).copy(nextWeekDate = null))
        }
        setCurrent("93", "2026-09-07")
        val diary = DiaryViewModel(repository)
        try {
            suspend fun assertWeek(id: String, date: String) {
                val state = diary.uiState.first { !it.isSyncing && it.selectedQuarterId == id &&
                    it.days.singleOrNull()?.dateIso == date && it.hasWeekMetadata }
                assertEquals(date, state.currentWeekKey)
                assertEquals(date, state.currentWeekDate.toString())
                assertEquals("Математика", state.days.single().lessons.single().subject)
            }
            assertWeek("93", "2026-09-07")
            setCurrent("94", "2026-11-09")
            diary.sync(force = true)
            assertWeek("94", "2026-11-09")

            remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 9, 7), null, "93").copy(nextWeekDate = null))
            diary.selectQuarter("93")
            assertWeek("93", "2026-09-07")
            setCurrent("95", "2027-01-11")
            repository.syncDiary(force = true).getOrThrow()
            diary.uiState.first { state -> state.quarters.any { it.id == "95" && it.isCurrent } }
            assertWeek("93", "2026-09-07")
            diary.loadCurrentWeek()
            assertWeek("95", "2027-01-11")
        } finally {
            diary.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `an empty report card cannot erase cached marks and a retry is not throttled`() = runTest {
        val subject = "История"
        database.termMarkDao().insertTermMarks(listOf(TermMarkEntity("test", "1000001", subject, quarter1 = "8")))
        remote.termResult = Result.success(emptyList())
        assertTrue(repository.syncTermMarks().isFailure)
        assertEquals("8", repository.getTermMarks().first().single().quarter1)
        remote.termResult = Result.success(listOf(TermMarkItem(subject, quarter1 = "9")))
        repository.syncTermMarks().getOrThrow()
        assertEquals("9", repository.getTermMarks().first().single().quarter1)
    }

    @Test
    fun `a failed report card insert rolls back the entire card and allows an immediate retry`() = runTest {
        val dao = database.termMarkDao()
        val old = TermMarkEntity("old", "1000001", "История", quarter1 = "8")
        dao.insertTermMarks(listOf(old))
        val updated = listOf(TermMarkItem("История", quarter1 = "9"), TermMarkItem("Физика", quarter1 = "10"))
        remote.termResult = Result.success(updated)
        val db = database.openHelper.writableDatabase
        db.execSQL("CREATE TRIGGER fail_card BEFORE INSERT ON term_marks WHEN NEW.subject = 'Физика' " +
            "BEGIN SELECT RAISE(ABORT, 'card write error'); END")

        val error = runCatching { repository.syncTermMarks().getOrThrow() }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("card write error"))
        assertEquals(listOf(old), dao.getTermMarks("1000001").first())
        db.execSQL("DROP TRIGGER fail_card")
        repository.syncTermMarks().getOrThrow()
        assertEquals(updated, repository.getTermMarks().first())
    }

    @Test
    fun `a failed first week write restores the old report card and quarter tabs together`() = runTest {
        seedQuarter()
        val old = TermMarkItem("Физика", quarter1 = "8")
        remote.termResult = Result.success(listOf(old))
        repository.syncTermMarks().getOrThrow()
        val next = (97..100).map { QuarterTab("$it", "${it - 96}", it == 97) }
        remote.containerResult = Result.success(DiaryContainer("1000001", next))
        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 9, 7), null, "97").copy(nextWeekDate = null))
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_week BEFORE INSERT ON lessons BEGIN SELECT RAISE(ABORT, 'week write error'); END"
        )

        val error = runCatching { repository.syncDiary(force = true).getOrThrow() }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("week write error"))
        assertEquals(listOf(old), repository.getTermMarks().first())
        assertEquals("93", repository.getQuarters().first().single().id)
        assertTrue(repository.getDaysWithLessons("97").first().isEmpty())
    }

    @Test
    fun `a report request spanning the new year cannot restore old marks or throttle the new card`() = runTest {
        seedQuarter()
        val requested = CompletableDeferred<Unit>()
        val releaseReport = CompletableDeferred<Unit>()
        remote.termResult = Result.success(listOf(TermMarkItem("Физика", quarter1 = "8")))
        remote.onTermRequest = { requested.complete(Unit); releaseReport.await() }
        val oldRequest = async { repository.syncTermMarks().getOrThrow() }
        requested.await()

        val newCard = listOf(TermMarkItem("История", quarter1 = "10"))
        remote.termResult = Result.success(newCard)
        val next = (97..100).map { QuarterTab("$it", "${it - 96}", it == 97) }
        remote.containerResult = Result.success(DiaryContainer("1000001", next))
        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 9, 7), null, "97").copy(nextWeekDate = null))
        val requestedWeek = CompletableDeferred<Unit>()
        remote.onWeekRequest = { requestedWeek.complete(Unit) }
        val rollover = async { repository.syncDiary(force = true).getOrThrow() }
        requestedWeek.await()
        releaseReport.complete(Unit)
        oldRequest.await()
        rollover.await()
        repository.syncTermMarks().getOrThrow()
        assertEquals(next, repository.getQuarters().first())
        assertEquals(newCard, repository.getTermMarks().first())
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `subject forecasts without lessons follow updates and removal of the report card`() = runTest(timeout = 15.seconds) {
        seedQuarter()
        database.termMarkDao().insertTermMarks(listOf(TermMarkEntity("old", "1000001", "История", quarter1 = "8")))
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val analytics = AnalyticsViewModel(repository)
        try {
            analytics.uiState.first { it.selectedQuarterId == "93" && it.termMarks.isNotEmpty() && !it.isSyncingTermMarks }
            analytics.selectQuarter("93")
            analytics.uiState.first { !it.isLoadingQuarter && it.summaries.singleOrNull()?.predictedGrade == 8 }

            remote.termResult = Result.success(listOf(TermMarkItem("История", quarter1 = "9")))
            analytics.syncTermMarks()
            val updated = analytics.uiState.first { it.termMarks.singleOrNull()?.quarter1 == "9" &&
                it.summaries.singleOrNull()?.predictedGrade == 9 }
            assertEquals(9.0, updated.overallAverage, 0.0)
            database.termMarkDao().clearTermMarks("1000001")
            val cleared = analytics.uiState.first { it.termMarks.isEmpty() && it.summaries.isEmpty() }
            assertEquals(0.0, cleared.overallAverage, 0.0)
        } finally {
            analytics.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `a settled forecast and its chart always describe the same selected quarter`() = runTest(timeout = 15.seconds) {
        database.diaryDao().insertQuarters((93..96).map { QuarterEntity("$it", "1000001", "${it - 92}", it == 93) })
        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 9, 7), null))
        repository.syncAllWeeksForQuarter("93").getOrThrow()
        remote.termResult = Result.success(listOf(TermMarkItem("Математика", quarter1 = "6", quarter2 = "8")))
        repository.syncTermMarks().getOrThrow()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val analytics = AnalyticsViewModel(repository)
        try {
            val first = analytics.uiState.first { it.overallAverage == 9.0 && it.termMarks.isNotEmpty() }
            assertEquals(9.0, first.gpaTrend.single().average, 0.0)
            // A change in the portal's current quarter can also switch the forecast.
            database.diaryDao().insertQuarters((93..96).map { QuarterEntity("$it", "1000001", "${it - 92}", it == 94) })
            val second = analytics.uiState.first { it.selectedQuarterId == "94" && !it.isLoadingQuarter }
            assertEquals(8.0, second.overallAverage, 0.0)
            assertTrue(second.gpaTrend.isEmpty())
            analytics.selectQuarter("93")
            val restored = analytics.uiState.first { it.selectedQuarterId == "93" && !it.isLoadingQuarter }
            assertEquals(9.0, restored.overallAverage, 0.0)
            assertEquals(restored.overallAverage, restored.gpaTrend.single().average, 0.0)
            analytics.selectQuarter("94")
            val manual = analytics.uiState.first { it.selectedQuarterId == "94" && !it.isLoadingQuarter }
            assertEquals(8.0, manual.overallAverage, 0.0)
            assertTrue(manual.gpaTrend.isEmpty())
        } finally {
            analytics.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `only a confirmed new school year retires the old report card`() = runTest {
        val dao = database.diaryDao()
        val old = (93..96).map { QuarterEntity("$it", "1000001", "${it - 92}", it == 95) }
        dao.insertQuarters(old)
        remote.termResult = Result.success(listOf(TermMarkItem("Физика", quarter1 = "8")))
        repository.syncTermMarks().getOrThrow()
        remote.termResult = Result.failure(IOException("offline"))
        remote.containerResult = Result.success(DiaryContainer("1000001", old.map { QuarterTab(it.id, it.label, it.id == "96") }))
        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 5, 18), null, "96").copy(nextWeekDate = null))
        repository.syncDiary(force = true).getOrThrow()
        assertEquals("8", repository.getTermMarks().first().single().quarter1)

        val next = (97..100).map { QuarterTab("$it", "${it - 96}", it == 97) }
        remote.containerResult = Result.success(DiaryContainer("1000001", next))
        assertTrue(repository.syncDiary(force = true).isFailure)
        assertEquals("8", repository.getTermMarks().first().single().quarter1)
        remote.weekResults[null] = Result.success(week(LocalDate.of(2026, 9, 7), null, "97").copy(nextWeekDate = null))
        repository.syncDiary(force = true).getOrThrow()
        assertTrue(repository.getTermMarks().first().isEmpty())
        assertEquals("9", repository.getDaysWithLessons("96").first().single().lessons.single().mark)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `offline paging uses the dates of cached weeks and drops stale navigation and absences`() = runTest {
        seedQuarter()
        val monday = LocalDate.of(2026, 9, 21)
        val previous = monday.minusWeeks(1)
        seedCachedDay(previous.toString())
        seedCachedDay(previous.minusWeeks(1).toString())
        remote.weekResults[null] = Result.success(week(monday, previous).copy(nextWeekDate = null, missedLessons = 3))
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val diary = DiaryViewModel(repository)
        try {
            diary.uiState.first { !it.isSyncing && it.missedLessons == 3 && it.canPrevWeek }
            suspend fun assertCachedWeek(date: LocalDate) {
                val state = diary.uiState.first { !it.isSyncing && it.syncErrorRes != null &&
                    it.days.singleOrNull()?.dateIso == date.toString() }
                assertEquals(date, state.currentWeekDate)
                assertFalse(state.hasWeekMetadata)
                assertEquals(null, state.missedLessons)
                assertTrue(state.canNextWeek)
                assertTrue(state.canPrevWeek)
            }
            diary.loadPrevWeek()
            assertCachedWeek(previous)
            diary.loadPrevWeek()
            assertCachedWeek(previous.minusWeeks(1))
            diary.loadNextWeek()
            assertCachedWeek(previous)
            diary.loadCurrentWeek()
            diary.uiState.first { !it.isSyncing && it.missedLessons == 3 && it.currentWeekDate == monday }
        } finally {
            diary.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `quick return to current week after paging does not reuse the previous week`() = runTest {
        seedQuarter()
        val monday = LocalDate.of(2026, 9, 14)
        val previous = monday.minusWeeks(1)
        remote.weekResults[null] = Result.success(week(monday, null).copy(nextWeekDate = null))
        remote.weekResults[previous] = Result.success(week(previous, null))
        repository.syncDiary().getOrThrow()
        assertEquals(monday, repository.currentWeek.value?.entry?.weekDate)
        repository.syncDiary(quarterId = "93", weekDate = previous).getOrThrow()
        assertEquals(previous, repository.currentWeek.value?.entry?.weekDate)
        repository.syncDiary(quarterId = "93").getOrThrow()
        assertEquals(monday, repository.currentWeek.value?.entry?.weekDate)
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
        var containerResult: Result<DiaryContainer> = Result.failure(IOException("unused"))
        var termResult: Result<List<TermMarkItem>> = Result.failure(IOException("unused"))
        var onTermRequest: suspend () -> Unit = {}
        var onProfileRequest: suspend () -> Unit = {}
        var onWeekRequest: () -> Unit = {}
        var requestedQuarter: String? = null

        var loginResult: Result<LoginResult> = Result.failure(IOException("unused"))

        override suspend fun login(username: String, password: String): Result<LoginResult> =
            loginResult

        override suspend fun getPupilProfile(subdomain: String, pupilId: String): Result<PupilProfile> {
            onProfileRequest()
            return Result.failure(IOException("unused"))
        }

        override suspend fun getDiaryContainer(subdomain: String, pupilId: String): Result<DiaryContainer> = containerResult

        override suspend fun getDiaryWeek(
            subdomain: String,
            pupilId: String,
            quarterId: String,
            weekDate: LocalDate?
        ): Result<WeekEntry> {
            requestedQuarter = quarterId
            onWeekRequest()
            return weekResults[weekDate] ?: Result.failure(IOException("no fixture for weekDate=$weekDate"))
        }

        override suspend fun getSchoolNews(subdomain: String): Result<List<NewsItem>> =
            Result.failure(IOException("unused"))

        override suspend fun getMessages(subdomain: String): Result<List<MessageDialog>> =
            Result.failure(IOException("unused"))

        override suspend fun getDiaryLastPage(
            subdomain: String,
            pupilId: String
        ): Result<List<TermMarkItem>> = termResult.also { onTermRequest() }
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
