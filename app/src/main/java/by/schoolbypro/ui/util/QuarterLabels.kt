package by.schoolbypro.ui.util

/**
 * Quarter labels arrive either as a bare number ("2") or as a legacy localized
 * label from older app versions / the schools.by page ("2 четверть", "2 чвэрць",
 * "Quarter 2"). Only the number matters for rendering; the UI rebuilds the
 * localized label through `cal_quarter_label`/plurals.
 */
// (?iu): Unicode-aware case-insensitive matching — plain IGNORE_CASE is ASCII-only on
// the JVM, so legacy uppercase labels ("2 ЧВЭРЦЬ") would fail to parse in unit tests.
internal val QUARTER_LABEL_REGEX =
    Regex(
        "(?iu)^(?:quarter\\s+)?(\\d+)(?:\\s*(?:-?я\\s*)?(?:четверть|чвэрць|quarter))?$"
    )

/**
 * Returns the quarter number encoded in [label], falling back to [index] + 1
 * only when the label is blank. Returns null when the label is non-blank but
 * cannot be parsed, so callers can keep the original text.
 */
internal fun parseQuarterNumber(label: String, index: Int): Int? {
    val trimmed = label.trim()
    val parsed = QUARTER_LABEL_REGEX.find(trimmed)
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
    return parsed ?: (index + 1).takeIf { trimmed.isBlank() }
}
