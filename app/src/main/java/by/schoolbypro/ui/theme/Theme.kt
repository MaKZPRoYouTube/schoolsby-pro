@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package by.schoolbypro.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import by.schoolbypro.data.security.LANGUAGE_SYSTEM
import androidx.compose.ui.unit.sp
import by.schoolbypro.R

/**
 * Inter is the closest open-source equivalent to SF Pro: neutral, highly legible
 * and, unlike the previous display font, it ships a complete Cyrillic subset.
 * A single variable font file covers every weight, so the APK gains Cyrillic
 * support without shipping four separate weight files.
 */
private fun inter(weight: Int) = Font(
    resId = R.font.inter_variable,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        // Optical size axis: tighter spacing for display sizes, looser for text.
        FontVariation.Setting("opsz", if (weight >= 600) 28f else 16f)
    )
)

val InterFontFamily = FontFamily(
    inter(400),
    inter(500),
    inter(600),
    inter(700)
)

val SchoolByTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.4).sp
    ),
    displayMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.35).sp
    ),
    displaySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.15).sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.05).sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.05).sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

fun TextStyle.withTabularNumerals(): TextStyle = copy(fontFeatureSettings = "tnum")

val SchoolByShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Immutable
data class AppearanceConfig(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.PANTONE_CLASSIC_BLUE,
    val markStyle: MarkStyle = MarkStyle.GLASS_SQUIRCLE,
    val powerSavingMode: Boolean = false,
    /** True when the OS "remove animations" accessibility setting is on (or power saving). */
    val reduceMotion: Boolean = false,
    /** Frostier glass (Apple Reduce Transparency analogue). */
    val reduceTransparency: Boolean = false,
    /** Near-opaque glass with strong edges (Apple Increase Contrast analogue). */
    val increaseContrast: Boolean = false,
    /** 0 = ultra-clear .. 1 = fully tinted (Apple Liquid Glass slider, default mid). */
    val glassClarity: Float = 0.5f,
    val languageCode: String = LANGUAGE_SYSTEM,
    val isDark: Boolean = false
)

val LocalAppearance = staticCompositionLocalOf { AppearanceConfig() }

@Immutable
data class UiDensity(
    val isCompact: Boolean = false,
    val horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
    val cardPadding: androidx.compose.ui.unit.Dp = 16.dp,
    val sectionSpacing: androidx.compose.ui.unit.Dp = 12.dp,
    val rowHorizontalPadding: androidx.compose.ui.unit.Dp = 14.dp,
    val rowVerticalPadding: androidx.compose.ui.unit.Dp = 10.dp,
    val badgeSize: androidx.compose.ui.unit.Dp = 36.dp,
    val smallBadgeSize: androidx.compose.ui.unit.Dp = 30.dp
) {
    companion object {
        fun forWidth(availableWidth: androidx.compose.ui.unit.Dp): UiDensity {
            val compact = availableWidth < 380.dp
            return if (compact) {
                UiDensity(
                    isCompact = true,
                    horizontalPadding = 12.dp,
                    cardPadding = 12.dp,
                    sectionSpacing = 9.dp,
                    rowHorizontalPadding = 12.dp,
                    rowVerticalPadding = 8.dp,
                    badgeSize = 32.dp,
                    smallBadgeSize = 26.dp
                )
            } else {
                UiDensity()
            }
        }
    }
}

val LocalUiDensity = staticCompositionLocalOf { UiDensity() }

/**
 * Apple Liquid Glass concentric curvature formula:
 * R_inner = max(0, R_outer - inset)
 */
fun concentricRadius(outerRadius: Dp, inset: Dp): Dp = (outerRadius - inset).coerceAtLeast(0.dp)

@Composable
fun SchoolByTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPalette: AccentPalette = AccentPalette.PANTONE_CLASSIC_BLUE,
    markStyle: MarkStyle = MarkStyle.GLASS_SQUIRCLE,
    powerSavingMode: Boolean = false,
    reduceMotion: Boolean = false,
    reduceTransparency: Boolean = false,
    increaseContrast: Boolean = false,
    glassClarity: Float = 0.5f,
    languageCode: String = LANGUAGE_SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accentPalette.darkPrimary,
            onPrimary = accentPalette.darkOnPrimary,
            primaryContainer = accentPalette.darkContainer,
            onPrimaryContainer = Color(0xFFD7E7FF),
            inversePrimary = accentPalette.darkPrimary,
            secondary = Color(0xFFA1A1A6),
            onSecondary = Color(0xFF1C1C1E),
            secondaryContainer = DarkSurfaceVariant,
            onSecondaryContainer = Color(0xFFE5E5EA),
            tertiary = Color(0xFF64D988),
            onTertiary = Color(0xFF06240D),
            tertiaryContainer = Color(0xFF10331A),
            onTertiaryContainer = Color(0xFFB9F5C6),
            background = DarkBackground,
            onBackground = DarkOnBackground,
            surface = DarkSurface,
            onSurface = DarkOnBackground,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceVariant,
            surfaceTint = accentPalette.darkPrimary,
            inverseSurface = Color(0xFFF2F2F7),
            inverseOnSurface = Color(0xFF1C1C1E),
            error = Color(0xFFFF938C),
            onError = Color(0xFF2B0705),
            errorContainer = Color(0xFF3D161A),
            onErrorContainer = Color(0xFFFFD6D3),
            outline = Color(0xFF909096),
            outlineVariant = DarkOutlineVariant,
            scrim = Color(0xFF000000),
            surfaceBright = Color(0xFF2C2C2E),
            surfaceDim = Color(0xFF0A0A0A),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF141416),
            surfaceContainer = Color(0xFF18181A),
            surfaceContainerHigh = Color(0xFF232325),
            surfaceContainerHighest = Color(0xFF2C2C2E)
        )
    } else {
        lightColorScheme(
            primary = accentPalette.lightPrimary,
            onPrimary = accentPalette.lightOnPrimary,
            primaryContainer = accentPalette.lightContainer,
            onPrimaryContainer = accentPalette.lightPrimary,
            inversePrimary = accentPalette.darkPrimary,
            secondary = LightOnSurfaceVariant,
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = LightSurfaceVariant,
            onSecondaryContainer = Color(0xFF1C1C1E),
            tertiary = Color(0xFF155F2A),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFE2F6E7),
            onTertiaryContainer = Color(0xFF0B3D1B),
            background = LightBackground,
            onBackground = LightOnBackground,
            surface = LightSurface,
            onSurface = LightOnBackground,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightOnSurfaceVariant,
            surfaceTint = accentPalette.lightPrimary,
            inverseSurface = Color(0xFF1C1C1E),
            inverseOnSurface = Color(0xFFF2F2F7),
            error = Color(0xFFAC1818),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFE6E5),
            onErrorContainer = Color(0xFF7F1D1D),
            outline = Color(0xFF717178),
            outlineVariant = LightOutlineVariant,
            scrim = Color(0xFF000000),
            surfaceBright = Color(0xFFFFFFFF),
            surfaceDim = Color(0xFFDCDCDC),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF7F7F9),
            surfaceContainer = Color(0xFFF2F2F7),
            surfaceContainerHigh = Color(0xFFECECF0),
            surfaceContainerHighest = Color(0xFFE5E5EA)
        )
    }

    val config = AppearanceConfig(
        themeMode = themeMode,
        accentPalette = accentPalette,
        markStyle = markStyle,
        powerSavingMode = powerSavingMode,
        reduceMotion = powerSavingMode || reduceMotion,
        reduceTransparency = reduceTransparency,
        increaseContrast = increaseContrast,
        glassClarity = glassClarity.coerceIn(0f, 1f),
        languageCode = languageCode,
        isDark = isDark
    )

    CompositionLocalProvider(LocalAppearance provides config) {
        MaterialTheme(
            colorScheme = if (!increaseContrast) colorScheme else colorScheme.copy(
                onSurfaceVariant = colorScheme.onSurface,
                tertiary = if (isDark) Color(0xFFACFFC5) else Color(0xFF003A13),
                error = if (isDark) Color(0xFFFFC8C3) else Color(0xFF720000),
                outline = colorScheme.onSurface,
                outlineVariant = colorScheme.onSurfaceVariant
            ),
            typography = SchoolByTypography,
            shapes = SchoolByShapes,
            content = content
        )
    }
}
