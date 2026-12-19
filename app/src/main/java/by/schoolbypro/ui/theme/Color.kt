package by.schoolbypro.ui.theme

import androidx.compose.ui.graphics.Color

enum class ThemeMode(val id: Int) {
    SYSTEM(0),
    LIGHT(1),
    DARK(2);

    companion object {
        fun fromId(id: Int): ThemeMode = entries.find { it.id == id } ?: SYSTEM
    }
}

enum class AccentPalette(
    val id: String,
    val labelRu: String,
    val labelBe: String,
    val labelEn: String,
    val lightPrimary: Color,
    val darkPrimary: Color,
    val lightContainer: Color,
    val darkContainer: Color,
    val lightOnPrimary: Color = Color.White,
    val darkOnPrimary: Color = Color(0xFF06111E),
    val isPantone: Boolean = true,
    val pantoneYear: Int,
    val pantoneCode: String
) {
    // Single-row 8-color Pantone Color of the Year Collection (maximally distinct hues + Pantone 2027)
    PANTONE_CLASSIC_BLUE(
        id = "PANTONE_CLASSIC_BLUE",
        labelRu = "Classic Blue",
        labelBe = "Classic Blue",
        labelEn = "Classic Blue",
        lightPrimary = Color(0xFF0F4C81), // PANTONE 19-4052 Classic Blue
        darkPrimary = Color(0xFF60A5FA),
        lightContainer = Color(0xFFE3F0FC),
        darkContainer = Color(0xFF132B47),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF061526),
        pantoneYear = 2020,
        pantoneCode = "19-4052"
    ),
    PANTONE_AQUA_SPLASH(
        id = "PANTONE_AQUA_SPLASH",
        labelRu = "Aqua Splash",
        labelBe = "Aqua Splash",
        labelEn = "Aqua Splash",
        lightPrimary = Color(0xFF0B6E77), // PANTONE 14-4812 Aqua Splash, deepened for 4.5:1 small-text contrast
        darkPrimary = Color(0xFF85CED1),
        lightContainer = Color(0xFFE3F7F8),
        darkContainer = Color(0xFF103438),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF042225),
        pantoneYear = 2027,
        pantoneCode = "14-4812"
    ),
    PANTONE_EMERALD(
        id = "PANTONE_EMERALD",
        labelRu = "Emerald",
        labelBe = "Emerald",
        labelEn = "Emerald",
        lightPrimary = Color(0xFF007A5E), // PANTONE 17-5641 Emerald, deepened for 4.5:1 small-text contrast
        darkPrimary = Color(0xFF34D399),
        lightContainer = Color(0xFFE5F8F1),
        darkContainer = Color(0xFF0D2F25),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF032219),
        pantoneYear = 2013,
        pantoneCode = "17-5641"
    ),
    PANTONE_ILLUMINATING(
        id = "PANTONE_ILLUMINATING",
        labelRu = "Illuminating",
        labelBe = "Illuminating",
        labelEn = "Illuminating",
        lightPrimary = Color(0xFFA16207), // PANTONE 13-0647 Illuminating (#F5DF4D contrast-calibrated for light cards)
        darkPrimary = Color(0xFFF5DF4D),
        lightContainer = Color(0xFFFEF9DC),
        darkContainer = Color(0xFF332B0B),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF211A02),
        pantoneYear = 2021,
        pantoneCode = "13-0647"
    ),
    PANTONE_VIVA_MAGENTA(
        id = "PANTONE_VIVA_MAGENTA",
        labelRu = "Viva Magenta",
        labelBe = "Viva Magenta",
        labelEn = "Viva Magenta",
        lightPrimary = Color(0xFFBB2649), // PANTONE 18-1750 Viva Magenta
        darkPrimary = Color(0xFFF46B8B),
        lightContainer = Color(0xFFFCE8EE),
        darkContainer = Color(0xFF3B1522),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF2B0712),
        pantoneYear = 2023,
        pantoneCode = "18-1750"
    ),
    PANTONE_VERY_PERI(
        id = "PANTONE_VERY_PERI",
        labelRu = "Very Peri",
        labelBe = "Very Peri",
        labelEn = "Very Peri",
        lightPrimary = Color(0xFF5B5CA3), // PANTONE 17-3938 Very Peri, deepened for 4.5:1 small-text contrast
        darkPrimary = Color(0xFF9FA1EA),
        lightContainer = Color(0xFFECECFA),
        darkContainer = Color(0xFF212242),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF131438),
        pantoneYear = 2022,
        pantoneCode = "17-3938"
    ),
    PANTONE_MOCHA_MOUSSE(
        id = "PANTONE_MOCHA_MOUSSE",
        labelRu = "Mocha Mousse",
        labelBe = "Mocha Mousse",
        labelEn = "Mocha Mousse",
        lightPrimary = Color(0xFF8C624F), // PANTONE 17-1230 Mocha Mousse
        darkPrimary = Color(0xFFCFA28E),
        lightContainer = Color(0xFFF4ECE8),
        darkContainer = Color(0xFF33241D),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF231610),
        pantoneYear = 2025,
        pantoneCode = "17-1230"
    ),
    PANTONE_CLOUD_DANCER(
        id = "PANTONE_CLOUD_DANCER",
        labelRu = "Cloud Dancer",
        labelBe = "Cloud Dancer",
        labelEn = "Cloud Dancer",
        lightPrimary = Color(0xFF57534E), // PANTONE 11-4201 Cloud Dancer
        darkPrimary = Color(0xFFEAE6DF),
        lightContainer = Color(0xFFF0EEE9),
        darkContainer = Color(0xFF2B2926),
        lightOnPrimary = Color(0xFFFAF9F6),
        darkOnPrimary = Color(0xFF1C1917),
        pantoneYear = 2026,
        pantoneCode = "11-4201"
    );

    companion object {
        fun fromId(id: String): AccentPalette {
            return entries.find { it.id == id } ?: when (id) {
                "AZURE" -> PANTONE_CLASSIC_BLUE
                "INDIGO", "PANTONE_ULTRA_VIOLET" -> PANTONE_VERY_PERI
                "EMERALD" -> PANTONE_EMERALD
                "AMBER", "PANTONE_PEACH_FUZZ" -> PANTONE_ILLUMINATING
                "CRIMSON", "PANTONE_LIVING_CORAL" -> PANTONE_VIVA_MAGENTA
                "GRAPHITE", "PANTONE_ULTIMATE_GRAY" -> PANTONE_CLOUD_DANCER
                else -> PANTONE_CLASSIC_BLUE
            }
        }

        val pantonePalettes: List<AccentPalette> get() = entries
    }
}

enum class MarkStyle(val id: String) {
    GLASS_SQUIRCLE("GLASS_SQUIRCLE"),
    VIVID_PILL("VIVID_PILL"),
    MINIMAL_RING("MINIMAL_RING"),
    CLASSIC_TILE("CLASSIC_TILE");

    companion object {
        fun fromId(id: String): MarkStyle = entries.find { it.id == id } ?: GLASS_SQUIRCLE
    }
}

// Apple iOS 27 HIG Day / Night layered surface & separator tokens
val LightBackground = Color(0xFFF2F2F7)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE5E5EA)
val LightOutlineVariant = Color(0xFFC6C6C8)
val LightOnBackground = Color(0xFF000000)
val LightOnSurfaceVariant = Color(0xFF606064) // deepened from #6C6C70: 4.16 -> 4.99 on surfaceVariant

val DarkBackground = Color(0xFF000000)
val DarkSurface = Color(0xFF1C1C1E)
val DarkSurfaceVariant = Color(0xFF2C2C2E)
val DarkOutlineVariant = Color(0xFF38383A)
val DarkOnBackground = Color(0xFFFFFFFF)
val DarkOnSurfaceVariant = Color(0xFF98989F)

// Apple iOS System Grade & Status Colors (10-point Belarusian system)
val Grade10_9 = Color(0xFF248A3D)
val Grade8_7 = Color(0xFF0A84FF)
val Grade6_5 = Color(0xFFD97706)
// Deepened from #FF691A so white badge text keeps large-text contrast (3.56 vs 2.88).
val Grade4_3 = Color(0xFFEA580C)
val Grade2_1 = Color(0xFFFF3B30)
val GradeAbsent = Color(0xFFD70015)
val StatusPositive = Color(0xFF28CD41)

fun getGradeColor(grade: Int?): Color {
    return when (grade) {
        10, 9 -> Grade10_9
        8, 7 -> Grade8_7
        6, 5 -> Grade6_5
        4, 3 -> Grade4_3
        2, 1 -> Grade2_1
        else -> Color(0xFF8E8E93)
    }
}

// Calibrated grade *text* hues for tinted badge surfaces (HIG legibility: text must keep
// large-text contrast ≥ 3.0, small-text ≥ 4.5 where feasible). Mid oranges/reds wash out
// on light tints, while deep absence-red sinks on dark tints.
val Grade6_5TextLight = Color(0xFFB45309)
val Grade4_3TextLight = Color(0xFFC2410C)
val Grade2_1TextLight = Color(0xFFD92D20)
val GradeAbsentTextDark = Color(0xFFFF453A)

// Small trend-pill glyphs on same-hue tints (HIG legibility ≥ 4.5:1): bright green/red
// text on its own tint collapses as low as 1.7:1, so the glyph hue is deepened in light
// mode and lifted for dark-mode reds.
val DeltaUpTextLight = Color(0xFF1B6B2F)
val DeltaDownTextLight = Color(0xFFB91C1C)
val DeltaDownTextDark = Color(0xFFFF7A70)

/**
 * Grade color safe to render as *text* on tinted badge backgrounds. Fills, rings and
 * borders keep the vivid [getGradeColor] hues; only the glyph color is adjusted.
 */
fun getGradeTextColor(grade: Int?, isAbsent: Boolean, isDark: Boolean): Color {
    if (isAbsent) return if (isDark) GradeAbsentTextDark else GradeAbsent
    if (isDark) return getGradeColor(grade)
    return when (grade) {
        6, 5 -> Grade6_5TextLight
        4, 3 -> Grade4_3TextLight
        2, 1 -> Grade2_1TextLight
        else -> getGradeColor(grade)
    }
}
