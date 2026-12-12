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
    val isPantone: Boolean = false,
    val pantoneYear: Int? = null,
    val pantoneCode: String? = null
) {
    // Standard Minimalist Accents
    AZURE(
        id = "AZURE",
        labelRu = "Лазурный",
        labelBe = "Блакітны",
        labelEn = "Azure",
        lightPrimary = Color(0xFF2481CC),
        darkPrimary = Color(0xFF5EB5F7),
        lightContainer = Color(0xFFE3F2FD),
        darkContainer = Color(0xFF1A3248)
    ),
    INDIGO(
        id = "INDIGO",
        labelRu = "Индиго",
        labelBe = "Індыга",
        labelEn = "Indigo",
        lightPrimary = Color(0xFF4F46E5),
        darkPrimary = Color(0xFF818CF8),
        lightContainer = Color(0xFFEEF2FF),
        darkContainer = Color(0xFF1E1F42)
    ),
    EMERALD(
        id = "EMERALD",
        labelRu = "Изумруд",
        labelBe = "Ізумруд",
        labelEn = "Emerald",
        lightPrimary = Color(0xFF059669),
        darkPrimary = Color(0xFF34D399),
        lightContainer = Color(0xFFE6F9F1),
        darkContainer = Color(0xFF0E2F26)
    ),
    AMBER(
        id = "AMBER",
        labelRu = "Янтарь",
        labelBe = "Бурштын",
        labelEn = "Amber",
        lightPrimary = Color(0xFFD97706),
        darkPrimary = Color(0xFFFBBF24),
        lightContainer = Color(0xFFFFF6E5),
        darkContainer = Color(0xFF35260C),
        darkOnPrimary = Color(0xFF1F1402)
    ),
    CRIMSON(
        id = "CRIMSON",
        labelRu = "Коралл",
        labelBe = "Карал",
        labelEn = "Coral",
        lightPrimary = Color(0xFFE11D48),
        darkPrimary = Color(0xFFFB7185),
        lightContainer = Color(0xFFFFEBF0),
        darkContainer = Color(0xFF3A1421),
        darkOnPrimary = Color(0xFF2B0712)
    ),
    GRAPHITE(
        id = "GRAPHITE",
        labelRu = "Графит",
        labelBe = "Графіт",
        labelEn = "Graphite",
        lightPrimary = Color(0xFF334155),
        darkPrimary = Color(0xFFCBD5E1),
        lightContainer = Color(0xFFEFF2F7),
        darkContainer = Color(0xFF1E2430),
        darkOnPrimary = Color(0xFF0F172A)
    ),

    // Pantone Color of the Year Collection (2022–2026) — strict minimalist calibration
    PANTONE_CLOUD_DANCER(
        id = "PANTONE_CLOUD_DANCER",
        labelRu = "Cloud Dancer",
        labelBe = "Cloud Dancer",
        labelEn = "Cloud Dancer",
        lightPrimary = Color(0xFF57534E),
        darkPrimary = Color(0xFFEAE6DF), // PANTONE 11-4201 (#F0EEE9 calibrated)
        lightContainer = Color(0xFFF0EEE9),
        darkContainer = Color(0xFF2B2926),
        lightOnPrimary = Color(0xFFFAF9F6),
        darkOnPrimary = Color(0xFF1C1917),
        isPantone = true,
        pantoneYear = 2026,
        pantoneCode = "11-4201"
    ),
    PANTONE_MOCHA_MOUSSE(
        id = "PANTONE_MOCHA_MOUSSE",
        labelRu = "Mocha Mousse",
        labelBe = "Mocha Mousse",
        labelEn = "Mocha Mousse",
        lightPrimary = Color(0xFF8C624F), // PANTONE 17-1230 (#A47864 high-contrast light)
        darkPrimary = Color(0xFFCFA28E),
        lightContainer = Color(0xFFF4ECE8),
        darkContainer = Color(0xFF33241D),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF231610),
        isPantone = true,
        pantoneYear = 2025,
        pantoneCode = "17-1230"
    ),
    PANTONE_PEACH_FUZZ(
        id = "PANTONE_PEACH_FUZZ",
        labelRu = "Peach Fuzz",
        labelBe = "Peach Fuzz",
        labelEn = "Peach Fuzz",
        lightPrimary = Color(0xFFC2643B), // PANTONE 13-1023 (#FFBE98 calibrated for text legibility)
        darkPrimary = Color(0xFFFFBE98),
        lightContainer = Color(0xFFFFF0E7),
        darkContainer = Color(0xFF382217),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF2B1308),
        isPantone = true,
        pantoneYear = 2024,
        pantoneCode = "13-1023"
    ),
    PANTONE_VIVA_MAGENTA(
        id = "PANTONE_VIVA_MAGENTA",
        labelRu = "Viva Magenta",
        labelBe = "Viva Magenta",
        labelEn = "Viva Magenta",
        lightPrimary = Color(0xFFBB2649), // PANTONE 18-1750 (#BB2649 exact)
        darkPrimary = Color(0xFFF26B8A),
        lightContainer = Color(0xFFFCE8EE),
        darkContainer = Color(0xFF3B1522),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF2B0712),
        isPantone = true,
        pantoneYear = 2023,
        pantoneCode = "18-1750"
    ),
    PANTONE_VERY_PERI(
        id = "PANTONE_VERY_PERI",
        labelRu = "Very Peri",
        labelBe = "Very Peri",
        labelEn = "Very Peri",
        lightPrimary = Color(0xFF6667AB), // PANTONE 17-3938 (#6667AB exact)
        darkPrimary = Color(0xFF9FA1EA),
        lightContainer = Color(0xFFECECFA),
        darkContainer = Color(0xFF212242),
        lightOnPrimary = Color.White,
        darkOnPrimary = Color(0xFF131438),
        isPantone = true,
        pantoneYear = 2022,
        pantoneCode = "17-3938"
    );

    companion object {
        fun fromId(id: String): AccentPalette = entries.find { it.id == id } ?: AZURE
        val standardPalettes: List<AccentPalette> get() = entries.filter { !it.isPantone }
        val pantonePalettes: List<AccentPalette> get() = entries.filter { it.isPantone }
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

// Telegram Day / Night clean layered surface tokens
val LightBackground = Color(0xFFF0F2F5)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE7ECF3)
val LightOutlineVariant = Color(0xFFDCE3ED)
val LightOnBackground = Color(0xFF111827)
val LightOnSurfaceVariant = Color(0xFF64748B)

val DarkBackground = Color(0xFF0E1621)
val DarkSurface = Color(0xFF17212B)
val DarkSurfaceVariant = Color(0xFF202B36)
val DarkOutlineVariant = Color(0xFF263342)
val DarkOnBackground = Color(0xFFF1F5F9)
val DarkOnSurfaceVariant = Color(0xFF8A9BA8)

// Grade Colors (10-point Belarusian system — high-contrast 5-tier palette)
val Grade10_9 = Color(0xFF059669) // Vivid Emerald
val Grade8_7 = Color(0xFF0284C7)  // Crisp Sky Blue
val Grade6_5 = Color(0xFFD97706)  // Warm Amber
val Grade4_3 = Color(0xFFEA580C)  // Deep Orange
val Grade2_1 = Color(0xFFDC2626)  // Crimson Red
val GradeAbsent = Color(0xFFB91C1C)
val StatusPositive = Color(0xFF16A34A)

fun getGradeColor(grade: Int?): Color {
    return when (grade) {
        10, 9 -> Grade10_9
        8, 7 -> Grade8_7
        6, 5 -> Grade6_5
        4, 3 -> Grade4_3
        2, 1 -> Grade2_1
        else -> Color(0xFF64748B)
    }
}
