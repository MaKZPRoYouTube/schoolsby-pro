CREATE TABLE quarters (
    id TEXT NOT NULL PRIMARY KEY, pupilId TEXT NOT NULL, label TEXT NOT NULL, isCurrent INTEGER NOT NULL
);
CREATE TABLE days (
    id TEXT NOT NULL PRIMARY KEY, quarterId TEXT NOT NULL, weekId TEXT NOT NULL,
    label TEXT, orderIndex INTEGER NOT NULL
);
CREATE INDEX index_days_quarterId ON days (quarterId);
CREATE INDEX index_days_weekId ON days (weekId);
CREATE TABLE lessons (
    id TEXT NOT NULL PRIMARY KEY, dayId TEXT NOT NULL, quarterId TEXT NOT NULL, number INTEGER,
    subject TEXT NOT NULL, homework TEXT, homeworkLinksJoined TEXT NOT NULL, hasAttachment INTEGER NOT NULL,
    grade INTEGER, mark TEXT, looksLikeUpcomingTest INTEGER NOT NULL
);
CREATE INDEX index_lessons_dayId ON lessons (dayId);
CREATE INDEX index_lessons_quarterId ON lessons (quarterId);
CREATE INDEX index_lessons_subject ON lessons (subject);
CREATE TABLE subject_summaries (
    id TEXT NOT NULL PRIMARY KEY, pupilId TEXT NOT NULL, quarterId TEXT NOT NULL, subject TEXT NOT NULL,
    gradesCommaSeparated TEXT NOT NULL, averageGrade REAL NOT NULL, predictedGrade INTEGER NOT NULL,
    isAttested INTEGER NOT NULL, marksNeededForAttestation INTEGER NOT NULL
);
CREATE INDEX index_subject_summaries_pupilId ON subject_summaries (pupilId);
CREATE INDEX index_subject_summaries_quarterId ON subject_summaries (quarterId);
CREATE TABLE news (
    id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, date TEXT, snippet TEXT NOT NULL,
    url TEXT, fetchedAt INTEGER NOT NULL
);
CREATE TABLE term_marks (
    id TEXT NOT NULL PRIMARY KEY, pupilId TEXT NOT NULL, subject TEXT NOT NULL,
    quarter1 TEXT, quarter2 TEXT, quarter3 TEXT, quarter4 TEXT, yearMark TEXT, examMark TEXT, finalMark TEXT
);
CREATE INDEX index_term_marks_pupilId ON term_marks (pupilId);
CREATE INDEX index_term_marks_subject ON term_marks (subject);
