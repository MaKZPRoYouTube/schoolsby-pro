from pathlib import Path


def sub(path, old, new):
    p = Path(path)
    s = p.read_text()
    assert s.count(old) == 1, (path, old, s.count(old))
    p.write_text(s.replace(old, new))


G = "app/build.gradle.kts"
sub(G, "versionCode = 30", "versionCode = 31")
sub(G, 'versionName = "1.0.0-beta29"', 'versionName = "1.0.0-beta30"')

C = "app/src/main/java/by/schoolbypro/ui/components/GlassComponents.kt"
sub(C, """private fun rememberAmbientPhase(enabled: Boolean): Float {
    if (!enabled) return 0.31f
""", """private fun rememberAmbientPhase(enabled: Boolean): androidx.compose.runtime.State<Float> {
    if (!enabled) return remember { androidx.compose.runtime.mutableStateOf(0.31f) }
""")
sub(C, "    val phase by transition.animateFloat(\n", "    return transition.animateFloat(\n")
sub(C, """        label = "ambient_phase"
    )
    return phase
}""", """        label = "ambient_phase"
    )
}""")
# Read the animated value only while drawing, so a new frame does not recompose the screen.
sub(C, "val angle = phase * twoPi + orb.phase", "val angle = phase.value * twoPi + orb.phase")

sub("CHANGELOG.md", "## [Unreleased]\n", """## [Unreleased]

### 1.0.0-beta30
- При истечении сессии дневник и отметки о заданиях сохраняются.
- Кружок обновления не перекрывает заголовок.
- Правки заголовка дневника и нижнего края экрана.
- Анимированный фон больше не пересобирает экран на каждом кадре.
""")
