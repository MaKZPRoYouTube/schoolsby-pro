from pathlib import Path

p = Path("app/build.gradle.kts")
s = p.read_text()
for old, new in (("versionCode = 31", "versionCode = 32"),
                 ('versionName = "1.0.0-beta30"', 'versionName = "1.0.0-beta31"')):
    assert s.count(old) == 1, old
    s = s.replace(old, new)
p.write_text(s)
