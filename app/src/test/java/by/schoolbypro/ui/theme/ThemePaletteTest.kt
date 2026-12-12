package by.schoolbypro.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {

    @Test
    fun `pantone palettes cover 2022 through 2026 with unique IDs`() {
        val pantone = AccentPalette.pantonePalettes
        assertEquals(listOf(2026, 2025, 2024, 2023, 2022), pantone.map { it.pantoneYear })
        assertTrue(pantone.all { it.isPantone && !it.pantoneCode.isNullOrBlank() })

        val allIds = AccentPalette.entries.map { it.id }
        assertEquals(allIds.size, allIds.toSet().size)
        assertEquals(AccentPalette.PANTONE_MOCHA_MOUSSE, AccentPalette.fromId("PANTONE_MOCHA_MOUSSE"))
    }

    @Test
    fun `concentric radius follows Apple formula and clamps at zero`() {
        assertEquals(23.dp, concentricRadius(outerRadius = 28.dp, inset = 5.dp))
        assertEquals(14.dp, concentricRadius(outerRadius = 18.dp, inset = 4.dp))
        assertEquals(0.dp, concentricRadius(outerRadius = 4.dp, inset = 10.dp))
    }
}
