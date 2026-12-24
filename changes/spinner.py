import re
from pathlib import Path

# Like iOS: while refreshing, the list moves down to make room instead of hiding under the spinner.
for name in ("HomeScreen", "DiaryScreen"):
    p = Path(f"app/src/main/java/by/schoolbypro/ui/screens/{name}.kt")
    s = p.read_text()
    s, n = re.subn(
        r"^( *)PullToRefreshBox\(\n",
        lambda m: (
            f"{m[1]}val refreshShift by androidx.compose.animation.core.animateDpAsState(\n"
            f"{m[1]}    targetValue = if (state.isSyncing) 56.dp else 0.dp,\n"
            f"{m[1]}    label = \"refresh_shift\"\n"
            f"{m[1]})\n" + m[0]
        ),
        s, flags=re.M,
    )
    assert n == 1, (name, "box", n)
    s, n = re.subn(
        r"^( *)\.layerBackdrop\(listLayerBackdrop\)\n",
        lambda m: m[0] + f"{m[1]}.graphicsLayer {{ translationY = refreshShift.toPx() }}\n",
        s, flags=re.M,
    )
    assert n == 1, (name, "list", n)
    for imp in ("androidx.compose.ui.graphics.graphicsLayer", "androidx.compose.runtime.getValue"):
        if f"import {imp}\n" not in s:
            s = s.replace("\nimport ", f"\nimport {imp}\nimport ", 1)
    p.write_text(s)
