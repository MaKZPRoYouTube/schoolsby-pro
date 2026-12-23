from pathlib import Path

p = Path("app/src/main/java/by/schoolbypro/ui/components/GlassComponents.kt")
s = p.read_text()


def sub(old, new):
    global s
    assert s.count(old) == 1, (old, s.count(old))
    s = s.replace(old, new)


sub("""private fun rememberAmbientPhase(enabled: Boolean): Float {
    if (!enabled) return 0.31f
""", """private fun rememberAmbientPhase(enabled: Boolean): androidx.compose.runtime.State<Float> {
    if (!enabled) return remember { androidx.compose.runtime.mutableStateOf(0.31f) }
""")
sub("    val phase by transition.animateFloat(\n", "    return transition.animateFloat(\n")
sub("""        label = "ambient_phase"
    )
    return phase
}""", """        label = "ambient_phase"
    )
}""")
# Read the animated value only while drawing, so a new frame does not recompose the screen.
sub("val angle = phase * twoPi + orb.phase", "val angle = phase.value * twoPi + orb.phase")
p.write_text(s)
