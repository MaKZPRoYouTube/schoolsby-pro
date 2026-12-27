package by.schoolbypro.data.db

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35], application = Application::class)
class AppDatabaseMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "test-scholar-migration.db"

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    private suspend fun withRoom(block: suspend (AppDatabase) -> Unit) {
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_4_5)
            .build()
        try {
            block(db)
        } finally {
            db.close()
        }
    }

    @Test
    fun `v4 diary dates and summary marks survive migration and reopening`() = runTest {
        // There is no exported v4 JSON. This fixture models the documented v4
        // tables before dateIso and rawMarksJoined were introduced. Room checks
        // all tables and indices on upgrade, with no destructive fallback here.
        val schema = checkNotNull(javaClass.getResourceAsStream("/fixtures/diary_v4.sql"))
            .bufferedReader().use { it.readText() }
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
            schema.split(';').map(String::trim).filter(String::isNotEmpty).forEach { old.execSQL(it) }
            old.execSQL("INSERT INTO quarters VALUES ('93', '501', '1', 1)")
            old.execSQL("INSERT INTO days VALUES ('day1', '93', '2026-09-07', 'Понедельник, 7', 0)")
            old.execSQL("INSERT INTO lessons VALUES ('lesson1', 'day1', '93', 1, 'Физика', '№ 3', '', 0, 9, '9/8', 0)")
            old.execSQL("INSERT INTO subject_summaries VALUES ('s1', '501', '93', 'Физика', '9,8', 8.5, 9, 1, 0)")
            old.version = 4
        }

        withRoom { db ->
            val day = db.diaryDao().getAllDaysForQuarter("93").first().single()
            assertEquals("Понедельник, 7", day.label)
            assertNull(day.dateIso)
            val summary = db.subjectSummaryDao().getSummaries("501", "93").first().single()
            assertEquals("9,8", summary.gradesCommaSeparated)
            assertEquals("", summary.rawMarksJoined)
            db.diaryDao().insertDays(listOf(day.copy(dateIso = "2026-09-07")))
            db.subjectSummaryDao().insertSummaries(listOf(summary.copy(rawMarksJoined = "9/8")))
        }
        withRoom { db ->
            val quarter = db.diaryDao().getQuarters("501").first().single()
            assertEquals("93", quarter.id)
            val day = db.diaryDao().getAllDaysForQuarter(quarter.id).first().single()
            assertEquals("2026-09-07", day.dateIso)
            val lesson = db.diaryDao().getLessonsForDay(day.id).first().single()
            assertEquals("№ 3", lesson.homework)
            assertEquals("9/8", lesson.mark)
            assertEquals("9/8", db.subjectSummaryDao().getSummaries("501", quarter.id).first().single().rawMarksJoined)
        }
    }
}
