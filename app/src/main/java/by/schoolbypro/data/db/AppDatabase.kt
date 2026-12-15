package by.schoolbypro.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface DiaryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuarters(quarters: List<QuarterEntity>)

    @Query("SELECT * FROM quarters WHERE pupilId = :pupilId")
    fun getQuarters(pupilId: String): Flow<List<QuarterEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDays(days: List<DayEntryEntity>)

    // Default week (weekId == null): the latest stored week that is not in the future
    // relative to :currentWeekMonday (ISO Monday of the current week), falling back to
    // the nearest future week. Picking the plain maximum weekId would surface a
    // prefetched next week as "current" after restart/offline.
    @Query(
        "SELECT * FROM days WHERE quarterId = :quarterId AND weekId = " +
            "CASE WHEN :weekId IS NOT NULL AND :weekId != '' THEN :weekId " +
            "ELSE (SELECT weekId FROM days WHERE quarterId = :quarterId AND weekId != '' " +
            "ORDER BY (weekId LIKE '____-__-__') DESC, " +
            "CASE WHEN weekId LIKE '____-__-__' AND weekId <= :currentWeekMonday THEN 0 ELSE 1 END ASC, " +
            "CASE WHEN weekId <= :currentWeekMonday THEN weekId END DESC, " +
            "weekId ASC LIMIT 1) END " +
            "ORDER BY orderIndex ASC"
    )
    fun getDaysForQuarter(
        quarterId: String,
        weekId: String? = null,
        currentWeekMonday: String = ""
    ): Flow<List<DayEntryEntity>>

    @Query("SELECT * FROM days WHERE quarterId = :quarterId ORDER BY weekId ASC, orderIndex ASC")
    fun getAllDaysForQuarter(quarterId: String): Flow<List<DayEntryEntity>>

    @Query("SELECT DISTINCT weekId FROM days WHERE quarterId = :quarterId AND weekId != ''")
    suspend fun getLoadedWeekIds(quarterId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLessons(lessons: List<LessonEntity>)

    @Query("SELECT * FROM lessons WHERE dayId = :dayId ORDER BY number ASC")
    fun getLessonsForDay(dayId: String): Flow<List<LessonEntity>>

    @Query("SELECT * FROM lessons WHERE quarterId = :quarterId ORDER BY dayId ASC, number ASC")
    fun getAllLessonsForQuarter(quarterId: String): Flow<List<LessonEntity>>

    @Query("SELECT * FROM lessons WHERE quarterId = :quarterId AND (grade IS NOT NULL OR (mark IS NOT NULL AND mark != ''))")
    suspend fun getAllGradedLessons(quarterId: String): List<LessonEntity>

    @Query("SELECT * FROM lessons WHERE quarterId = :quarterId AND looksLikeUpcomingTest = 1")
    fun getUpcomingTests(quarterId: String): Flow<List<LessonEntity>>

    @Query("DELETE FROM days WHERE quarterId = :quarterId")
    suspend fun clearDaysForQuarter(quarterId: String)

    @Query("SELECT * FROM lessons WHERE dayId LIKE :dayIdPrefix ORDER BY number ASC")
    fun getLessonsForDayPrefix(dayIdPrefix: String): Flow<List<LessonEntity>>

    @Query("DELETE FROM days WHERE quarterId = :quarterId AND weekId = :weekId")
    suspend fun deleteDaysForWeek(quarterId: String, weekId: String)

    @Query("DELETE FROM lessons WHERE quarterId = :quarterId AND dayId LIKE :dayIdPrefix")
    suspend fun deleteLessonsForWeek(quarterId: String, dayIdPrefix: String)

    @Query("DELETE FROM lessons WHERE quarterId = :quarterId")
    suspend fun clearLessonsForQuarter(quarterId: String)

    @Query("DELETE FROM lessons WHERE quarterId = :quarterId AND dayId NOT IN (SELECT id FROM days WHERE quarterId = :quarterId)")
    suspend fun cleanupOrphanLessons(quarterId: String)

    @Transaction
    suspend fun replaceWeekData(
        quarterId: String,
        keysToDelete: List<String>,
        days: List<DayEntryEntity>,
        lessons: List<LessonEntity>
    ) {
        for (k in keysToDelete) {
            deleteDaysForWeek(quarterId, k)
            deleteLessonsForWeek(quarterId, "${quarterId}_${k}_%")
        }
        insertDays(days)
        insertLessons(lessons)
        cleanupOrphanLessons(quarterId)
    }

    @Transaction
    suspend fun replaceQuarterWeeks(
        quarterId: String,
        days: List<DayEntryEntity>,
        lessons: List<LessonEntity>
    ) {
        clearDaysForQuarter(quarterId)
        clearLessonsForQuarter(quarterId)
        insertDays(days)
        insertLessons(lessons)
        cleanupOrphanLessons(quarterId)
    }
}

@Dao
interface SubjectSummaryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSummaries(summaries: List<SubjectSummaryEntity>)

    @Query("SELECT * FROM subject_summaries WHERE pupilId = :pupilId AND quarterId = :quarterId ORDER BY subject ASC")
    fun getSummaries(pupilId: String, quarterId: String): Flow<List<SubjectSummaryEntity>>

    @Query("SELECT * FROM subject_summaries WHERE pupilId = :pupilId AND quarterId = :quarterId AND subject = :subject LIMIT 1")
    suspend fun getSummaryForSubject(pupilId: String, quarterId: String, subject: String): SubjectSummaryEntity?

    @Query("DELETE FROM subject_summaries WHERE pupilId = :pupilId AND quarterId = :quarterId")
    suspend fun clearSummariesForQuarter(pupilId: String, quarterId: String)

    @Transaction
    suspend fun replaceSummariesForQuarter(
        pupilId: String,
        quarterId: String,
        summaries: List<SubjectSummaryEntity>
    ) {
        clearSummariesForQuarter(pupilId, quarterId)
        if (summaries.isNotEmpty()) {
            insertSummaries(summaries)
        }
    }
}

@Dao
interface NewsDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNews(news: List<NewsEntity>)

    @Query("DELETE FROM news")
    suspend fun clearNews()

    @Query("SELECT * FROM news ORDER BY fetchedAt DESC")
    fun getAllNews(): Flow<List<NewsEntity>>

    @Transaction
    suspend fun replaceAllNews(news: List<NewsEntity>) {
        clearNews()
        if (news.isNotEmpty()) {
            insertNews(news)
        }
    }
}

@Dao
interface TermMarkDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTermMarks(marks: List<TermMarkEntity>)

    @Query("SELECT * FROM term_marks WHERE pupilId = :pupilId ORDER BY subject ASC")
    fun getTermMarks(pupilId: String): Flow<List<TermMarkEntity>>

    @Query("DELETE FROM term_marks WHERE pupilId = :pupilId")
    suspend fun clearTermMarks(pupilId: String)

    @Transaction
    suspend fun replaceTermMarks(pupilId: String, marks: List<TermMarkEntity>) {
        clearTermMarks(pupilId)
        if (marks.isNotEmpty()) {
            insertTermMarks(marks)
        }
    }
}

@Database(
    entities = [
        QuarterEntity::class,
        DayEntryEntity::class,
        LessonEntity::class,
        SubjectSummaryEntity::class,
        NewsEntity::class,
        TermMarkEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun diaryDao(): DiaryDao
    abstract fun subjectSummaryDao(): SubjectSummaryDao
    abstract fun newsDao(): NewsDao
    abstract fun termMarkDao(): TermMarkDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * v4 -> v5: `days.dateIso` and `subject_summaries.rawMarksJoined` were added.
         * Earlier releases used destructive migration, so this is the first schema
         * change users can keep their cached data through.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE days ADD COLUMN dateIso TEXT")
                db.execSQL(
                    "ALTER TABLE subject_summaries ADD COLUMN rawMarksJoined TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "schools_by_offline.db"
                ).addMigrations(MIGRATION_4_5)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
