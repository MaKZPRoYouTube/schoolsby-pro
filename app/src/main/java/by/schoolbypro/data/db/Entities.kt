package by.schoolbypro.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "quarters")
data class QuarterEntity(
    @PrimaryKey val id: String,
    val pupilId: String,
    val label: String,
    val isCurrent: Boolean
)

@Entity(
    tableName = "days",
    indices = [Index("quarterId"), Index("weekId")]
)
data class DayEntryEntity(
    @PrimaryKey val id: String,
    val quarterId: String,
    val weekId: String = "",
    val label: String?,
    val orderIndex: Int,
    val dateIso: String? = null
)

@Entity(
    tableName = "lessons",
    indices = [Index("dayId"), Index("quarterId"), Index("subject")]
)
data class LessonEntity(
    @PrimaryKey val id: String,
    val dayId: String,
    val quarterId: String,
    val number: Int?,
    val subject: String,
    val homework: String?,
    val homeworkLinksJoined: String,
    val hasAttachment: Boolean,
    val grade: Int?,
    val mark: String? = null,
    val looksLikeUpcomingTest: Boolean
)

@Entity(
    tableName = "subject_summaries",
    indices = [Index("pupilId"), Index("quarterId")]
)
data class SubjectSummaryEntity(
    @PrimaryKey val id: String,
    val pupilId: String,
    val quarterId: String,
    val subject: String,
    val gradesCommaSeparated: String,
    val rawMarksJoined: String = "",
    val averageGrade: Double,
    val predictedGrade: Int,
    val isAttested: Boolean,
    val marksNeededForAttestation: Int
)

@Entity(tableName = "news")
data class NewsEntity(
    @PrimaryKey val id: String,
    val title: String,
    val date: String?,
    val snippet: String,
    val url: String?,
    val fetchedAt: Long
)

@Entity(
    tableName = "term_marks",
    indices = [Index("pupilId"), Index("subject")]
)
data class TermMarkEntity(
    @PrimaryKey val id: String,
    val pupilId: String,
    val subject: String,
    val quarter1: String? = null,
    val quarter2: String? = null,
    val quarter3: String? = null,
    val quarter4: String? = null,
    val yearMark: String? = null,
    val examMark: String? = null,
    val finalMark: String? = null
)
