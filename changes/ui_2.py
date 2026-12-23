from pathlib import Path

p = Path("app/src/main/java/by/schoolbypro/ui/MainActivity.kt")
s = p.read_text()
old = "import androidx.compose.foundation.layout.navigationBarsPadding\n"
assert s.count(old) == 1
p.write_text(s.replace(old, "import androidx.compose.foundation.layout.navigationBars\n" + old))
