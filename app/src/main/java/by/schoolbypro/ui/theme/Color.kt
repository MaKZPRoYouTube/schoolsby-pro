package by.schoolbypro.ui.theme

import androidx.compose.ui.graphics.Color

// Primary Branding
val BrandBlueLight = Color(0xFF1E5BB0)
val BrandBlueDark = Color(0xFF90CAF9)
val BrandSurfaceLight = Color(0xFFF8FAFC)
val BrandSurfaceDark = Color(0xFF0F172A)
val BrandCardLight = Color(0xFFFFFFFF)
val BrandCardDark = Color(0xFF1E293B)

// Grade Colors (10-point Belarusian system)
val Grade10_9 = Color(0xFF15803D) // Dark Green / Excellent
val Grade8_7 = Color(0xFF4CAF50)  // Light Green / Good
val Grade6_5 = Color(0xFFF59E0B)  // Amber / Satisfactory
val Grade4_3 = Color(0xFFF97316)  // Orange / Poor
val Grade2_1 = Color(0xFFEF4444)  // Red / Very Poor

fun getGradeColor(grade: Int?): Color {
    return when (grade) {
        10, 9 -> Grade10_9
        8, 7 -> Grade8_7
        6, 5 -> Grade6_5
        4, 3 -> Grade4_3
        2, 1 -> Grade2_1
        else -> Color.Gray
    }
}
