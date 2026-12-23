from pathlib import Path

R = "app/src/main/res/"
U = "app/src/main/java/by/schoolbypro/ui/"


def sub(path, old, new):
    p = Path(path)
    s = p.read_text()
    assert s.count(old) == 1, (path, old, s.count(old))
    p.write_text(s.replace(old, new))


for folder, text in (("values", "Уроков: %1$d"), ("values-en", "Lessons: %1$d"), ("values-be", "Урокаў: %1$d")):
    sub(R + folder + "/strings.xml", "</resources>",
        f'    <string name="diary_lessons_count">{text}</string>\n</resources>')

D = U + "screens/DiaryScreen.kt"
sub(D, 'text = "${day.lessons.size}",', 'text = stringResource(R.string.diary_lessons_count, day.lessons.size),')
# The week switcher right below already shows the range; the collapsed top pill keeps it.
sub(D, """                    title = stringResource(R.string.diary_title),
                    subtitle = weekRangeLabel,
                    collapseFraction = collapseFraction
                )
            }

            item(key = "quarter_controls")""", """                    title = stringResource(R.string.diary_title),
                    collapseFraction = collapseFraction
                )
            }

            item(key = "quarter_controls")""")

M = U + "MainActivity.kt"
sub(M, "import androidx.compose.foundation.layout.navigationBarsPadding\n",
    "import androidx.compose.foundation.layout.navigationBarsPadding\n"
    "import androidx.compose.foundation.layout.windowInsetsBottomHeight\n"
    "import androidx.compose.foundation.layout.fillMaxWidth\n"
    "import androidx.compose.foundation.background\n")
sub(M, """                        LiquidGlassBottomBar(
                            items = navLabels,""", """                        // Keeps scrolling text from showing through the system navigation buttons.
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .windowInsetsBottomHeight(
                                    androidx.compose.foundation.layout.WindowInsets.navigationBars
                                )
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.92f))
                        )

                        LiquidGlassBottomBar(
                            items = navLabels,""")
