package by.schoolbypro.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NonGradedSubjectsTest {

    @Test
    fun homeroomVariantsAreNonGraded() {
        assertTrue(NonGradedSubjects.isNonGraded("Кл. час"))
        assertTrue(NonGradedSubjects.isNonGraded("Кл.час"))
        assertTrue(NonGradedSubjects.isNonGraded("Классный час"))
        assertTrue(NonGradedSubjects.isNonGraded("КЛАССНЫЙ ЧАС"))
        assertTrue(NonGradedSubjects.isNonGraded("Класны час"))
        assertTrue(NonGradedSubjects.isNonGraded("Homeroom"))
        assertTrue(NonGradedSubjects.isNonGraded("Homeroom (11A)"))
    }

    @Test
    fun regularSubjectsStayGraded() {
        assertFalse(NonGradedSubjects.isNonGraded("Англ. яз."))
        assertFalse(NonGradedSubjects.isNonGraded("Матем."))
        assertFalse(NonGradedSubjects.isNonGraded("Физ. к. и зд."))
        assertFalse(NonGradedSubjects.isNonGraded("Физическая культура"))
        assertFalse(NonGradedSubjects.isNonGraded("Бел. яз."))
        assertFalse(NonGradedSubjects.isNonGraded(""))
        assertFalse(NonGradedSubjects.isNonGraded("   "))
    }
}
