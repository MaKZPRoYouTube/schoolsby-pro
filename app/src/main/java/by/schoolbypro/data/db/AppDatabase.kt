package by.schoolbypro.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface DiaryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuarters(quarters: List<QuarterEntity>)

    @Query("SELECT * FROM quarters WHERE pupilId = :pupilId")
    fun getQuarters(pupilId: String): Flow<List<QuarterEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDays(days: List<DayEntryEntity>)

    @Query("SELECT * FROM days WHERE quarterId = :quarterId AND weekId = CASE WHEN :weekId IS NOT NULL AND :weekId != '' THEN :weekId ELSE (SELECT weekId FROM days WHERE quarterId = :quarterId ORDER BY id DESC LIMIT 1) END ORDER BY orderIndex ASC")
    fun getDaysForQuarter(quarterId: String, weekId: String? = null): Flow<List<DayEntryEntity>>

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
}

@Dao
interface NewsDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNews(news: List<NewsEntity>)

    @Query("SELECT * FROM news ORDER BY fetchedAt DESC")
    fun getAllNews(): Flow<List<NewsEntity>>
}

@Dao
interface TermMarkDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTermMarks(marks: List<TermMarkEntity>)

    @Query("SELECT * FROM term_marks WHERE pupilId = :pupilId ORDER BY subject ASC")
    fun getTermMarks(pupilId: String): Flow<List<TermMarkEntity>>

    @Query("DELETE FROM term_marks WHERE pupilId = :pupilId")
    suspend fun clearTermMarks(pupilId: String)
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
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun diaryDao(): DiaryDao
    abstract fun subjectSummaryDao(): SubjectSummaryDao
    abstract fun newsDao(): NewsDao
    abstract fun termMarkDao(): TermMarkDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "schools_by_offline.db"
                ).fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
