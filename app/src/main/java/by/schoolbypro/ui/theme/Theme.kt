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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import by.schoolbypro.data.security.LANGUAGE_SYSTEM
import androidx.compose.ui.unit.sp
import by.schoolbypro.R

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val SchoolByTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.45).sp
    ),
    displayMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 35.sp,
        letterSpacing = (-0.4).sp
    ),
    displaySmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.35).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.15).sp
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp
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
        fontSize = 14.sp,
        lineHeight = 18.sp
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
            onPrimaryContainer = Color(0xFFFFFFFF),
            secondary = accentPalette.darkPrimary.copy(alpha = 0.85f),
            tertiary = StatusPositive,
            background = DarkBackground,
            onBackground = DarkOnBackground,
            surface = DarkSurface,
            onSurface = DarkOnBackground,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceVariant,
            outlineVariant = DarkOutlineVariant,
            error = Color(0xFFFF453A),
            errorContainer = Color(0xFF3D161A),
            onErrorContainer = Color(0xFFFFD6D3)
        )
    } else {
        lightColorScheme(
            primary = accentPalette.lightPrimary,
            onPrimary = accentPalette.lightOnPrimary,
            primaryContainer = accentPalette.lightContainer,
            onPrimaryContainer = Color(0xFF000000),
            secondary = accentPalette.lightPrimary.copy(alpha = 0.85f),
            tertiary = Grade10_9,
            background = LightBackground,
            onBackground = LightOnBackground,
            surface = LightSurface,
            onSurface = LightOnBackground,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightOnSurfaceVariant,
            outlineVariant = LightOutlineVariant,
            error = Color(0xFFFF3B30),
            errorContainer = Color(0xFFFFE6E5),
            onErrorContainer = Color(0xFF7F1D1D)
        )
    }

    val config = AppearanceConfig(
        themeMode = themeMode,
        accentPalette = accentPalette,
        markStyle = markStyle,
        powerSavingMode = powerSavingMode,
        languageCode = languageCode,
        isDark = isDark
    )

    CompositionLocalProvider(LocalAppearance provides config) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SchoolByTypography,
            shapes = SchoolByShapes,
            content = content
        )
    }
}
