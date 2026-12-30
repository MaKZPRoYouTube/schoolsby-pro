package by.schoolbypro.ui.components

import androidx.compose.ui.unit.dp
import by.schoolbypro.ui.theme.AppearanceConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassOpticsTest {

    @Test
    fun `thumbs keep an opaque fallback when a lens cannot be drawn`() {
        val appearance = AppearanceConfig()
        assertTrue(appearance.allowsLens(31))
        assertFalse(appearance.allowsLens(30))
        assertFalse(appearance.copy(reduceTransparency = true).allowsLens(35))
        assertFalse(appearance.copy(increaseContrast = true).allowsLens(35))
        assertFalse(appearance.copy(reduceMotion = true).allowsLens(35))
        assertFalse(appearance.copy(powerSavingMode = true).allowsLens(35))
    }

    @Test
    fun `lens surface alpha stays crystal clear at minimum clarity and lifts cleanly`() {
        val lightClear = resolveLensSurfaceAlpha(
            isDark = false,
            glassClarity = 0f,
            reduceTransparency = false,
            increaseContrast = false
        )
        val lightTinted = resolveLensSurfaceAlpha(
            isDark = false,
            glassClarity = 1f,
            reduceTransparency = false,
            increaseContrast = false
        )
        val darkClear = resolveLensSurfaceAlpha(
            isDark = true,
            glassClarity = 0f,
            reduceTransparency = false,
            increaseContrast = false
        )

        assertTrue(lightTinted > lightClear)
        assertTrue(darkClear > lightClear)
        assertTrue(lightClear in 0.01f..0.04f)
    }

    @Test
    fun `lens blur stays near zero at minimum clarity and increases refraction sharpness`() {
        val clearBlur = resolveLensBlurRadius(
            baseBlur = 6.dp,
            glassClarity = 0f,
            reduceTransparency = false,
            increaseContrast = false
        )
        val midBlur = resolveLensBlurRadius(
            baseBlur = 6.dp,
            glassClarity = 0.5f,
            reduceTransparency = false,
            increaseContrast = false
        )
        val frostedBlur = resolveLensBlurRadius(
            baseBlur = 6.dp,
            glassClarity = 1f,
            reduceTransparency = false,
            increaseContrast = false
        )
        val clearRefraction = resolveLensRefractionScale(
            glassClarity = 0f,
            reduceTransparency = false
        )
        val frostedRefraction = resolveLensRefractionScale(
            glassClarity = 1f,
            reduceTransparency = false
        )

        assertTrue(clearBlur < 0.45.dp)
        assertTrue(midBlur > clearBlur)
        assertTrue(frostedBlur > midBlur)
        assertTrue(clearRefraction > frostedRefraction)
    }

    @Test
    fun `reduceTransparency and increaseContrast raise glass opacity across chrome`() {
        val baseChrome = resolveGlassChromeAlpha(
            isDark = false,
            glassClarity = 0.5f,
            reduceTransparency = false,
            increaseContrast = false,
            reduceMotion = false
        )
        val reducedChrome = resolveGlassChromeAlpha(
            isDark = false,
            glassClarity = 0.5f,
            reduceTransparency = true,
            increaseContrast = false,
            reduceMotion = false
        )
        val contrastChrome = resolveGlassChromeAlpha(
            isDark = false,
            glassClarity = 0f,
            reduceTransparency = false,
            increaseContrast = true,
            reduceMotion = false
        )

        assertTrue(reducedChrome > baseChrome)
        assertTrue(contrastChrome >= 0.90f)
    }

    @Test
    fun `top bar alpha is transparent at rest and adapts when scrolled`() {
        val atRest = resolveTopBarSurfaceAlpha(
            isDark = true,
            scrollProgress = 0f,
            blurActive = true,
            glassClarity = 0.5f,
            reduceTransparency = false,
            increaseContrast = false,
            reduceMotion = false
        )
        val scrolledBlur = resolveTopBarSurfaceAlpha(
            isDark = true,
            scrollProgress = 1f,
            blurActive = true,
            glassClarity = 0.5f,
            reduceTransparency = false,
            increaseContrast = false,
            reduceMotion = false
        )
        val scrolledContrast = resolveTopBarSurfaceAlpha(
            isDark = true,
            scrollProgress = 1f,
            blurActive = false,
            glassClarity = 0.5f,
            reduceTransparency = false,
            increaseContrast = true,
            reduceMotion = false
        )
        val scrolledReducedMotion = resolveTopBarSurfaceAlpha(
            isDark = false,
            scrollProgress = 1f,
            blurActive = false,
            glassClarity = 0.5f,
            reduceTransparency = false,
            increaseContrast = false,
            reduceMotion = true
        )

        assertEquals(0f, atRest, 0.0001f)
        assertTrue(scrolledBlur in 0.1f..0.6f)
        assertTrue(scrolledContrast >= 0.88f)
        assertEquals(1f, scrolledReducedMotion, 0.0001f)
    }

    @Test
    fun `dialog surface and rim intensity respond cleanly to accessibility flags`() {
        val defaultDialog = resolveDialogSurfaceAlpha(
            isDark = true,
            reduceTransparency = false,
            increaseContrast = false
        )
        val contrastDialog = resolveDialogSurfaceAlpha(
            isDark = true,
            reduceTransparency = false,
            increaseContrast = true
        )

        assertTrue(contrastDialog > defaultDialog)
        assertEquals(1.25f, resolveRimIntensity(increaseContrast = true, reduceMotion = false), 0.0001f)
        assertEquals(0.45f, resolveRimIntensity(increaseContrast = false, reduceMotion = true), 0.0001f)
        assertEquals(1f, resolveRimIntensity(increaseContrast = false, reduceMotion = false), 0.0001f)
    }
}
