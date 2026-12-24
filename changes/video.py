import re
from pathlib import Path

A = "app/src/main/java/by/schoolbypro/"
R = "app/src/main/res/"


def sub(path, old, new, count=1):
    p = Path(path)
    s = p.read_text()
    assert s.count(old) == count, (path, old, s.count(old))
    p.write_text(s.replace(old, new))


H = A + "ui/screens/HomeScreen.kt"
D = A + "ui/screens/DiaryScreen.kt"

# 1. The greeting carries the name only, not the class.
sub(H, "val studentName = state.studentName?.takeIf { it.isNotBlank() }",
    'val studentName = state.studentName?.replace(Regex("""\\s*,\\s*\\d{1,2}\\b.*$"""), "")?.takeIf { it.isNotBlank() }')

# 2. Numbered placeholder rows without any content are not lessons.
sub(A + "data/model/Diary.kt", "    val isAbsent: Boolean\n", """    /** An empty numbered row from the site's timetable: no subject, task, mark or file. */
    val isBlankSlot: Boolean
        get() = subject.trim().trimEnd('.').all { it.isDigit() } && homework.isNullOrBlank() &&
            mark.isNullOrBlank() && grade == null && homeworkLinks.isEmpty() && !hasAttachment

    val isAbsent: Boolean
""")
p = Path(A + "data/repository/SchoolsByRepository.kt")
s, n = re.subn(
    r"(extractLessonIndex\(it\.id, it\.dayId, it\.number\) \}\n( *)\.map \{ it\.toDomain\(\) \}\n)",
    lambda m: m[1] + m[2] + ".filterNot { it.isBlankSlot }\n",
    p.read_text(),
)
assert n == 2, n
p.write_text(s)

# 3. Day headers name the month.
sub(D, "text = day.label ?: day.dateIso ?: stringResource(R.string.diary_title),", """text = day.dateIso?.let { iso ->
                runCatching {
                    LocalDate.parse(iso).format(
                        DateTimeFormatter.ofPattern("EEEE, d MMMM", java.util.Locale.getDefault())
                    ).replaceFirstChar { it.uppercase() }
                }.getOrNull()
            } ?: day.label ?: stringResource(R.string.diary_title),""")

# 4. Last day of a quarter.
sub(H, """        BelarusSchoolCalendar.AcademicPhase.QUARTER ->
            pluralStringResource(""", """        BelarusSchoolCalendar.AcademicPhase.QUARTER ->
            if (status.daysRemaining.toInt() == 0) {
                stringResource(R.string.cal_quarter_last_day, status.quarterNumber ?: 1)
            } else pluralStringResource(""")
for folder, text in (("values", "Последний день %1$d четверти"),
                     ("values-en", "Last day of quarter %1$d"),
                     ("values-be", "Апошні дзень %1$d чвэрці")):
    sub(R + folder + "/strings.xml", "</resources>",
        f'    <string name="cal_quarter_last_day">{text}</string>\n</resources>')

# 5. The old tab leaves at once, so two screens never show through each other.
sub(A + "ui/MainActivity.kt", "else -> tween(140)\n                                },\n                                label = \"tab_enter_",
    "else -> tween(0)\n                                },\n                                label = \"tab_enter_")

# 6. A denser scroll edge under the floating top pills.
C = A + "ui/components/GlassComponents.kt"
sub(C, "(scrimPeakAlpha * (0.28f + 0.56f * animatedProgress))", "(scrimPeakAlpha * (0.28f + 0.68f * animatedProgress))")
sub(C, "(scrimPeakAlpha * (0.04f + 0.34f * animatedProgress))", "(scrimPeakAlpha * (0.04f + 0.66f * animatedProgress))")

# 7. Only a pull by the user moves the list; background and week loading do not.
for path in (H, D):
    p = Path(path)
    s = p.read_text()
    start = s.index("        val refreshShift by ")
    end = s.index("        LazyColumn(", start)
    block = s[start:end]
    block = block.replace("if (state.isSyncing) 56.dp", "if (pulled) 56.dp")
    block = block.replace("isRefreshing = state.isSyncing", "isRefreshing = pulled")
    block, n = re.subn(r"onRefresh = \{", "onRefresh = { userRefresh = true;", block)
    assert n == 1 and block.count("pulled") == 3, (path, n, block)
    head = (
        "        var userRefresh by androidx.compose.runtime.remember {\n"
        "            androidx.compose.runtime.mutableStateOf(false)\n"
        "        }\n"
        "        androidx.compose.runtime.LaunchedEffect(state.isSyncing) {\n"
        "            if (!state.isSyncing) userRefresh = false\n"
        "        }\n"
        "        val pulled = userRefresh && state.isSyncing\n"
    )
    s = s[:start] + head + block + s[end:]
    for imp in ("androidx.compose.runtime.setValue",):
        if f"import {imp}\n" not in s:
            s = s.replace("\nimport ", f"\nimport {imp}\nimport ", 1)
    p.write_text(s)

T = Path("app/src/test/java/by/schoolbypro/data/model/BlankSlotTest.kt")
T.parent.mkdir(parents=True, exist_ok=True)
T.write_text("""package by.schoolbypro.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlankSlotTest {
    private fun lesson(subject: String, homework: String? = null) =
        Lesson(1, subject, homework, emptyList(), false, null, null, false)

    @Test
    fun onlyEmptyNumberedRowsAreBlank() {
        assertTrue(lesson("7.").isBlankSlot)
        assertFalse(lesson("7.", "§ 1").isBlankSlot)
        assertFalse(lesson("Физика").isBlankSlot)
    }
}
""")
