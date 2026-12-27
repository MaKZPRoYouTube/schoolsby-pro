package by.schoolbypro.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/** Reformat on app language changes, even when the device language stays the same. */
@Composable
fun formatGradeAverage(value: Double): String =
    String.format(LocalConfiguration.current.locales[0], "%.2f", value)
