package by.schoolbypro.ui

import by.schoolbypro.worker.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationNavigationTest {

    @Test
    fun `notification action and extra route directly to DIARY tab`() {
        assertEquals(
            NavigationTab.DIARY,
            resolveNavigationTabForAction(
                action = NotificationHelper.ACTION_OPEN_DIARY,
                targetTabExtra = null
            )
        )
        assertEquals(
            NavigationTab.DIARY,
            resolveNavigationTabForAction(
                action = NotificationHelper.ACTION_OPEN_DIARY,
                targetTabExtra = NotificationHelper.TARGET_TAB_DIARY
            )
        )
        assertEquals(
            NavigationTab.DIARY,
            resolveNavigationTabForAction(
                action = null,
                targetTabExtra = NotificationHelper.TARGET_TAB_DIARY
            )
        )
    }

    @Test
    fun `standard launcher intent leaves initial tab unchanged`() {
        assertNull(
            resolveNavigationTabForAction(
                action = "android.intent.action.MAIN",
                targetTabExtra = null
            )
        )
        assertNull(
            resolveNavigationTabForAction(
                action = null,
                targetTabExtra = "unknown"
            )
        )
    }
}
