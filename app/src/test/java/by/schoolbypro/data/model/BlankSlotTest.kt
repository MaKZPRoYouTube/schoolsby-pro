package by.schoolbypro.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlankSlotTest {
    private fun lesson(subject: String, homework: String? = null) =
        Lesson(1, subject, homework, emptyList(), false, null, null, false)

    @Test
    fun onlyEmptyNumberedRowsAreBlank() {
        assertTrue(lesson("7.").isBlankSlot)
        assertTrue(lesson("7.\u00a0").isBlankSlot)
        assertTrue(lesson("7. —").isBlankSlot)
        assertTrue(lesson("-").isBlankSlot)
        assertTrue(lesson("   \u200b").isBlankSlot)
        assertFalse(lesson("7.", "§ 1").isBlankSlot)
        assertFalse(lesson("Физика").isBlankSlot)
        assertFalse(lesson("Физ-ра").isBlankSlot)
    }
}
