package by.schoolbypro.data.demo

import by.schoolbypro.data.model.DayEntry
import by.schoolbypro.data.model.Lesson
import by.schoolbypro.data.model.LoginResult
import by.schoolbypro.data.model.NewsItem
import by.schoolbypro.data.model.QuarterTab
import by.schoolbypro.data.model.TermMarkItem
import by.schoolbypro.data.model.WeekEntry
import by.schoolbypro.domain.BelarusSchoolCalendar
import by.schoolbypro.domain.model.DayWithLessons
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Isolated offline Demo dataset for testing the full Scholar UI, iOS 27 animations,
 * and live progressive weekly GPA recalculation without connecting to geo-blocked schools.by.
 */
object DemoSchoolData {

    const val DEMO_SUBDOMAIN = "demo"
    const val DEMO_PUPIL_ID = "demo_10a"
    const val DEMO_PUPIL_NAME = "Артём Ковалёв"
    const val DEMO_SCHOOL_NAME = "Гимназия № 1 им. Ф. Скорины"
    const val DEMO_CLASS_NAME = "10 «А»"

    fun loginResult(): LoginResult = LoginResult(
        subdomain = DEMO_SUBDOMAIN,
        pupilId = DEMO_PUPIL_ID,
        pupilName = DEMO_PUPIL_NAME,
        schoolName = DEMO_SCHOOL_NAME,
        className = DEMO_CLASS_NAME
    )

    fun quarters(today: LocalDate = LocalDate.now()): List<QuarterTab> {
        val cal = BelarusSchoolCalendar.getStatus(today = today, className = DEMO_CLASS_NAME)
        // Between terms the diary opens on the last lessons, not on a future term.
        val activeIdx = cal.quarterNumber ?: when (val next = cal.nextQuarterNumber) {
            null, 1 -> 4
            else -> next - 1
        }
        return (1..4).map { q ->
            QuarterTab(
                id = "demo_q$q",
                label = q.toString(),
                isCurrent = q == activeIdx
            )
        }
    }

    fun resolveQuarterNumber(quarterId: String?): Int {
        val digits = quarterId?.filter { it.isDigit() }?.toIntOrNull()
        return digits?.coerceIn(1, 4) ?: 2
    }

    private fun formatDayLabel(date: LocalDate): String {
        val locale = Locale.getDefault()
        val raw = date.format(DateTimeFormatter.ofPattern("EEEE, d MMM", locale))
        return raw.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString()
        }
    }

    /**
     * Up to four weeks, newest first. At the start of a term the history can be shorter.
     * Marks are intentionally arranged so week 0 starts around ~7.80 GPA and climbs progressively to ~8.85 as weeks 1..3 stream in.
     */
    fun getWeeksForQuarter(
        quarterId: String,
        today: LocalDate = LocalDate.now()
    ): List<WeekEntry> {
        val qNum = resolveQuarterNumber(quarterId)
        val range = requireNotNull(BelarusSchoolCalendar.getQuarterDateRange(
            qNum, today, BelarusSchoolCalendar.extractGradeLevel(DEMO_CLASS_NAME)
        ))
        // The demo timetable runs Monday–Friday. A term may start on a weekend.
        val firstLesson = if (range.start.dayOfWeek.value > 5) {
            range.start.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        } else range.start
        val baseMonday = today.coerceIn(firstLesson, range.endInclusive)
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weeks = (0..3).mapNotNull { offset ->
            val monday = baseMonday.minusWeeks(offset.toLong())
            if (monday.plusDays(4) < firstLesson) return@mapNotNull null
            val days = buildDaysForWeek(monday, offset, qNum).mapNotNull { day ->
                val date = LocalDate.parse(day.dateIso)
                when {
                    date !in range -> null
                    date > today -> day.withoutMarks()
                    else -> day
                }
            }
            if (days.isEmpty()) null else monday to days
        }
        return weeks.mapIndexed { offset, (weekMon, days) ->
            val prevMon = weeks.getOrNull(offset + 1)?.first
            val nextMon = weeks.getOrNull(offset - 1)?.first
            val weekId = "${DEMO_PUPIL_ID}_${quarterId}_$weekMon"
            WeekEntry(
                weekId = weekId,
                weekDate = weekMon,
                hasExtendedPackage = true,
                missedLessons = days.sumOf { day -> day.lessons.count { it.isAbsent } },
                missedUnexcused = 0,
                isSigned = offset > 0,
                prevWeekDate = prevMon,
                nextWeekDate = nextMon,
                days = days
            )
        }
    }

    fun getWeekForDate(
        quarterId: String,
        weekDate: LocalDate?,
        today: LocalDate = LocalDate.now()
    ): WeekEntry {
        val all = getWeeksForQuarter(quarterId, today)
        if (weekDate == null) return all.first()
        val targetMonday = weekDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return all.minByOrNull {
            kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(it.weekDate ?: targetMonday, targetMonday))
        } ?: all.first()
    }

    // Keep the timetable, homework, attachments and test flags before a lesson takes place.
    private fun DayEntry.withoutMarks() = copy(lessons = lessons.map { it.copy(grade = null, mark = null) })

    /** The dashboard can preview Monday without adding future grades to the four-week history. */
    fun nextMondayHomework(today: LocalDate): DayWithLessons? {
        if (today.dayOfWeek.value < DayOfWeek.FRIDAY.value) return null
        val status = BelarusSchoolCalendar.getStatus(today, DEMO_CLASS_NAME)
        val quarter = status.quarterNumber ?: return null
        val monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        if (status.phase != BelarusSchoolCalendar.AcademicPhase.QUARTER || monday > status.phaseEnd) return null
        val day = buildDaysForWeek(monday, 0, quarter).first().withoutMarks()
        return DayWithLessons(
            // The same day ID saveWeekData will assign when this week becomes current.
            dayId = "demo_q${quarter}_${monday}_0",
            label = day.label,
            dateIso = day.dateIso,
            lessons = day.lessons
        )
    }

    private fun buildDaysForWeek(monday: LocalDate, weekOffset: Int, qNum: Int): List<DayEntry> {
        val tue = monday.plusDays(1)
        val wed = monday.plusDays(2)
        val thu = monday.plusDays(3)
        val fri = monday.plusDays(4)

        return when (weekOffset) {
            // Current week (loaded first -> modest starting marks so GPA clearly improves as past weeks arrive)
            0 -> listOf(
                DayEntry(
                    label = formatDayLabel(monday),
                    dateIso = monday.toString(),
                    lessons = listOf(
                        Lesson(1, "Математика", "§ 14, № 2.41–2.45", emptyList(), false, 8, "8", false),
                        Lesson(2, "Русский язык", "Упр. 184, повторить орфограммы", emptyList(), false, 7, "7", false),
                        Lesson(3, "Физика", "Задачи с. 92 № 3–5", listOf("https://schools.by"), true, 8, "8", false),
                        Lesson(4, "Английский язык", "WB p. 44 ex. 1–3", emptyList(), false, 9, "9", false),
                        Lesson(5, "История Беларуси", "§ 11, конспект", emptyList(), false, 7, "7", false)
                    )
                ),
                DayEntry(
                    label = formatDayLabel(tue),
                    dateIso = tue.toString(),
                    lessons = listOf(
                        Lesson(1, "Беларуская мова", "Практ. 112 (пісьмова)", emptyList(), false, 8, "8", false),
                        Lesson(2, "Информатика", "Подготовиться к практической работе (Python)", emptyList(), false, null, null, false),
                        Lesson(3, "Химия", "Подготовиться к контрольной работе по теме «Спирты»", emptyList(), false, 7, "7", true),
                        Lesson(4, "Биология", "§ 18, таблица в тетради", emptyList(), false, null, "н", false),
                        Lesson(5, "Английский язык", "SB p. 51 reading", emptyList(), false, null, null, false)
                    )
                ),
                DayEntry(
                    label = formatDayLabel(wed),
                    dateIso = wed.toString(),
                    lessons = listOf(
                        Lesson(1, "Математика", "§ 15, № 2.50, 2.52", emptyList(), false, null, null, false),
                        Lesson(2, "Физика", "Лабораторная работа № 3 — оформить вывод", listOf("https://schools.by"), true, null, null, false),
                        Lesson(3, "Всемирная история", "§ 14, вопросы устно", emptyList(), false, 8, "8", false),
                        Lesson(4, "Допризывная подготовка (ДПЮ)", "Повторить устав, подготовить форму", emptyList(), false, null, null, false),
                        Lesson(5, "Обществоведение", "Подготовить сообщение по теме", emptyList(), false, null, null, false)
                    )
                ),
                DayEntry(
                    label = formatDayLabel(thu),
                    dateIso = thu.toString(),
                    lessons = listOf(
                        Lesson(1, "Русская литература", "Подготовиться к сочинению", emptyList(), false, null, null, true),
                        Lesson(2, "Информатика", "Решить 3 задачи на списки", emptyList(), false, null, null, false),
                        Lesson(3, "География", "Контурная карта с. 12", emptyList(), false, null, null, false),
                        Lesson(4, "Физика", "§ 19, формулы", emptyList(), false, null, null, false)
                    )
                ),
                DayEntry(
                    label = formatDayLabel(fri),
                    dateIso = fri.toString(),
                    lessons = listOf(
                        Lesson(1, "Математика", "Самостоятельная работа: подготовка по вариантам", emptyList(), false, null, null, true),
                        Lesson(2, "Английский язык", "Essay draft (120 words)", emptyList(), false, null, null, false),
                        Lesson(3, "Беларуская літаратура", "Вывучыць верш на памяць", emptyList(), false, null, null, false),
                        Lesson(4, "Химия", "Повторить § 12", emptyList(), false, null, null, false)
                    )
                )
            )

            // Past week 1
            1 -> listOf(
                DayEntry(
                    label = formatDayLabel(monday),
                    dateIso = monday.toString(),
                    lessons = listOf(
                        Lesson(1, "Математика", "№ 2.28–2.32", emptyList(), false, 9, "9", false),
                        Lesson(2, "Русский язык", "Сочинение-рассуждение", emptyList(), false, 9, "9/8", false),
                        Lesson(3, "Информатика", "Алгоритмы сортировки", emptyList(), false, 10, "10", false),
                        Lesson(4, "Физика", "§ 17", emptyList(), false, 9, "9", false)
                    )
                ),
                DayEntry(
                    label = formatDayLabel(wed),
                    dateIso = wed.toString(),
                    lessons = listOf(
                        Lesson(1, "Беларуская мова", "Практ. 104", emptyList(), false, 9, "9", false),
                        Lesson(2, "История Беларуси", "§ 10", emptyList(), false, 9, "9", false),
                        Lesson(3, "Английский язык", "Unit 4 test", emptyList(), false, 10, "10", false),
                        Lesson(4, "Допризывная подготовка (ДПЮ)", "Строевая подготовка", emptyList(), false, 10, "10", false)
                    )
                ),
                DayEntry(
                    label = formatDayLabel(fri),
                    dateIso = fri.toString(),
                    lessons = listOf(
                        Lesson(1, "Химия", "§ 11, задачи", emptyList(), false, 8, "8", false),
                        Lesson(2, "Биология", "§ 17", emptyList(), false, 9, "9", false),
                        Lesson(3, "Русская литература", "Анализ текста", emptyList(), false, 9, "9", false)
                    )
                )
            )

            // Past week 2
            2 -> listOf(
                DayEntry(
                    label = formatDayLabel(monday),
                    dateIso = monday.toString(),
                    lessons = listOf(
                        Lesson(1, "Математика", "№ 2.15–2.20", emptyList(), false, 10, "10", false),
                        Lesson(2, "Физика", "Лаб. работа № 2", emptyList(), false, 10, "10", false),
                        Lesson(3, "Информатика", "Функции и модули", emptyList(), false, 10, "10", false),
                        Lesson(4, "Всемирная история", "§ 12", emptyList(), false, 9, "9", false)
                    )
                ),
                DayEntry(
                    label = formatDayLabel(thu),
                    dateIso = thu.toString(),
                    lessons = listOf(
                        Lesson(1, "Беларуская мова", "Дыктант", emptyList(), false, 9, "9/9", false),
                        Lesson(2, "Беларуская літаратура", "Пераказ", emptyList(), false, 9, "9", false),
                        Lesson(3, "География", "§ 9", emptyList(), false, 8, "8", false),
                        Lesson(4, "Обществоведение", "§ 8", emptyList(), false, 9, "9", false)
                    )
                )
            )

            // Past week 3
            else -> listOf(
                DayEntry(
                    label = formatDayLabel(tue),
                    dateIso = tue.toString(),
                    lessons = listOf(
                        Lesson(1, "Математика", "Повторение (ч. $qNum)", emptyList(), false, 9, "9", false),
                        Lesson(2, "Русский язык", "Упр. 160", emptyList(), false, 9, "9", false),
                        Lesson(3, "Английский язык", "Listening quiz", emptyList(), false, 9, "9", false),
                        Lesson(4, "Допризывная подготовка (ДПЮ)", "Основы безопасности", emptyList(), false, 10, "10", false)
                    )
                ),
                DayEntry(
                    label = formatDayLabel(thu),
                    dateIso = thu.toString(),
                    lessons = listOf(
                        Lesson(1, "История Беларуси", "§ 9", emptyList(), false, 9, "9", false),
                        Lesson(2, "Химия", "§ 10", emptyList(), false, 9, "9", false),
                        Lesson(3, "Биология", "§ 15", emptyList(), false, 9, "9", false),
                        Lesson(4, "Информатика", "Тест по массивам", emptyList(), false, 10, "10", false)
                    )
                )
            )
        }
    }

    fun getTermMarks(today: LocalDate = LocalDate.now()): List<TermMarkItem> {
        val firstTerm = requireNotNull(BelarusSchoolCalendar.getQuarterDateRange(1, today, 10))
        return if (today < firstTerm.endInclusive) {
            firstTermResults.map { it.copy(quarter1 = null) }
        } else firstTermResults
    }

    private val firstTermResults = listOf(
        TermMarkItem("Математика", quarter1 = "9"),
        TermMarkItem("Физика", quarter1 = "9"),
        TermMarkItem("Информатика", quarter1 = "10"),
        TermMarkItem("Английский язык", quarter1 = "9"),
        TermMarkItem("Русский язык", quarter1 = "8"),
        TermMarkItem("Русская литература", quarter1 = "9"),
        TermMarkItem("Беларуская мова", quarter1 = "9"),
        TermMarkItem("Беларуская літаратура", quarter1 = "9"),
        TermMarkItem("История Беларуси", quarter1 = "8"),
        TermMarkItem("Всемирная история", quarter1 = "9"),
        TermMarkItem("Химия", quarter1 = "8"),
        TermMarkItem("Биология", quarter1 = "9"),
        TermMarkItem("География", quarter1 = "8"),
        TermMarkItem("Обществоведение", quarter1 = "9"),
        TermMarkItem("Допризывная подготовка (ДПЮ)", quarter1 = "10")
    )

    fun getNews(): List<NewsItem> = listOf(
        NewsItem(
            id = "demo_news_1",
            title = "Зимний олимпиадный интенсив по информатике и математике",
            date = "12 декабря",
            snippet = "Приглашаем учащихся 9–11 классов на разбор олимпиадных задач в кабинете 304 по субботам в 10:00.",
            url = "https://schools.by"
        ),
        NewsItem(
            id = "demo_news_2",
            title = "График сдачи учебников и работы читального зала перед каникулами",
            date = "10 декабря",
            snippet = "Библиотека открыта ежедневно с 08:30 до 17:00. Просьба проверить задолженности до конца четверти.",
            url = "https://schools.by"
        ),
        NewsItem(
            id = "demo_news_3",
            title = "Консультации по подготовке к республиканским контрольным",
            date = "8 декабря",
            snippet = "Актуальное расписание дополнительных занятий размещено на стенде учебного корпуса.",
            url = "https://schools.by"
        )
    )
}
