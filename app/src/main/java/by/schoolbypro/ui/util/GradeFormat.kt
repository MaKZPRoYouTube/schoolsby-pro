package by.schoolbypro.ui.util

import java.util.Locale

/**
 * Formats a grade average (GPA) for display using the device locale, so Russian and
 * Belarusian users see "9,50" while English users see "9.50". Previously hard-coded
 * to `Locale.US`, which forced the dot separator on every locale.
 */
fun formatGradeAverage(value: Double): String =
    String.format(Locale.getDefault(), "%.2f", value)
