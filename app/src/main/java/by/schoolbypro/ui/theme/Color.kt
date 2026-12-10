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
    val darkContainer: Color
) {
    AZURE(
        id = "AZURE",
        labelRu = "Лазурный",
        labelBe = "Блакітны",
        labelEn = "Azure",
        lightPrimary = Color(0xFF0066CC),
        darkPrimary = Color(0xFF3898FF),
        lightContainer = Color(0xFFE5F1FF),
        darkContainer = Color(0xFF142A45)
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
        darkContainer = Color(0xFF35260C)
    ),
    CRIMSON(
        id = "CRIMSON",
        labelRu = "Коралл",
        labelBe = "Карал",
        labelEn = "Coral",
        lightPrimary = Color(0xFFE11D48),
        darkPrimary = Color(0xFFFB7185),
        lightContainer = Color(0xFFFFEBF0),
        darkContainer = Color(0xFF3A1421)
    ),
    GRAPHITE(
        id = "GRAPHITE",
        labelRu = "Графит",
        labelBe = "Графіт",
        labelEn = "Graphite",
        lightPrimary = Color(0xFF334155),
        darkPrimary = Color(0xFFCBD5E1),
        lightContainer = Color(0xFFEFF2F7),
        darkContainer = Color(0xFF1E2430)
    );

    companion object {
        fun fromId(id: String): AccentPalette = entries.find { it.id == id } ?: AZURE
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

// iOS 27 & Windows 11 Porcelain / Obsidian Surface Tokens
val LightBackground = Color(0xFFF3F6FB)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE8EEF7)
val LightOutlineVariant = Color(0xFFD5DFED)
val LightOnBackground = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF526075)

val DarkBackground = Color(0xFF090C12)
val DarkSurface = Color(0xFF131924)
val DarkSurfaceVariant = Color(0xFF1B2433)
val DarkOutlineVariant = Color(0xFF283346)
val DarkOnBackground = Color(0xFFF1F5F9)
val DarkOnSurfaceVariant = Color(0xFF94A3B8)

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
