package by.schoolbypro.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {

    @Test
    fun `small text has at least AA contrast on solid theme surfaces`() {
        fun checkPair(name: String, a: Color, b: Color) {
            val x = a.luminance() + 0.05f
            val y = b.luminance() + 0.05f
            val ratio = maxOf(x, y) / minOf(x, y)
            assertTrue("$name: $ratio", ratio >= 4.5f)
        }
        checkPair("light secondary", LightOnSurfaceVariant, LightSurfaceVariant)
        checkPair("dark secondary", DarkOnSurfaceVariant, DarkSurfaceVariant)
        checkPair("light selected segment", LightOnBackground, LightSurface)
        checkPair("dark selected segment", DarkOnBackground, DarkSelectedSegment)
        assertEquals(1f, DarkSelectedSegment.alpha, 0f)
        AccentPalette.entries.forEach { p ->
            checkPair("${p.id} light", p.lightOnPrimary, p.lightPrimary)
            checkPair("${p.id} dark", p.darkOnPrimary, p.darkPrimary)
            checkPair("${p.id} light badge", p.lightPrimary, p.lightContainer)
            checkPair("${p.id} dark badge", p.darkPrimary, p.darkContainer)
        }
    }

    @Test
    fun `pantone palettes include 2027 Aqua Splash and 8 distinct colors with unique IDs`() {
        val pantone = AccentPalette.pantonePalettes
        assertEquals(8, pantone.size)
        assertEquals(listOf(2020, 2027, 2013, 2021, 2023, 2022, 2025, 2026), pantone.map { it.pantoneYear })
        assertTrue(pantone.all { it.isPantone && it.pantoneCode.isNotBlank() })

        val aqua2027 = AccentPalette.PANTONE_AQUA_SPLASH
        assertEquals(2027, aqua2027.pantoneYear)
        assertEquals("14-4812", aqua2027.pantoneCode)

        val allIds = AccentPalette.entries.map { it.id }
        assertEquals(allIds.size, allIds.toSet().size)
        assertEquals(allIds.size, AccentPalette.entries.map { it.pantoneCode }.toSet().size)
        assertEquals(allIds.size, AccentPalette.entries.map { it.lightPrimary }.toSet().size)
        assertEquals(allIds.size, AccentPalette.entries.map { it.darkPrimary }.toSet().size)

        assertEquals(AccentPalette.PANTONE_CLASSIC_BLUE, AccentPalette.fromId("AZURE"))
        assertEquals(AccentPalette.PANTONE_VERY_PERI, AccentPalette.fromId("INDIGO"))
        assertEquals(AccentPalette.PANTONE_VERY_PERI, AccentPalette.fromId("PANTONE_ULTRA_VIOLET"))
        assertEquals(AccentPalette.PANTONE_VIVA_MAGENTA, AccentPalette.fromId("CRIMSON"))
        assertEquals(AccentPalette.PANTONE_VIVA_MAGENTA, AccentPalette.fromId("PANTONE_LIVING_CORAL"))
        assertEquals(AccentPalette.PANTONE_ILLUMINATING, AccentPalette.fromId("AMBER"))
        assertEquals(AccentPalette.PANTONE_ILLUMINATING, AccentPalette.fromId("PANTONE_PEACH_FUZZ"))
        assertEquals(AccentPalette.PANTONE_CLOUD_DANCER, AccentPalette.fromId("GRAPHITE"))
        assertEquals(AccentPalette.PANTONE_CLOUD_DANCER, AccentPalette.fromId("PANTONE_ULTIMATE_GRAY"))
        assertEquals(AccentPalette.PANTONE_EMERALD, AccentPalette.fromId("EMERALD"))
        assertEquals(AccentPalette.PANTONE_MOCHA_MOUSSE, AccentPalette.fromId("PANTONE_MOCHA_MOUSSE"))
    }

    @Test
    fun `concentric radius follows Apple formula and clamps at zero`() {
        assertEquals(23.dp, concentricRadius(outerRadius = 28.dp, inset = 5.dp))
        assertEquals(14.dp, concentricRadius(outerRadius = 18.dp, inset = 4.dp))
        assertEquals(0.dp, concentricRadius(outerRadius = 4.dp, inset = 10.dp))
    }
}
