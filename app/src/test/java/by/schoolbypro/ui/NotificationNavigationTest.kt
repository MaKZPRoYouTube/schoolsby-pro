package by.schoolbypro.ui

import by.schoolbypro.domain.model.NewMarkEvent
import by.schoolbypro.worker.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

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

    @Test
    fun `real grade 9 without dayLabel is not mislabeled as test notification`() {
        val realMark = NewMarkEvent(
            subject = "Физика",
            grade = 9,
            dayLabel = null,
            markDisplay = "9"
        )
        assertEquals(
            "Сегодня: Физика — 9",
            NotificationHelper.resolveMarkText(
                locale = Locale.forLanguageTag("ru"),
                testMarkText = "Оценка 9 за работу на уроке",
                todayLabel = "Сегодня",
                event = realMark
            )
        )
    }

    @Test
    fun `test notification uses dedicated test mark description`() {
        val testMark = NewMarkEvent(
            subject = "Математика",
            grade = 9,
            dayLabel = null,
            markDisplay = "9",
            isTest = true
        )
        assertEquals(
            "Оценка 9 за работу на уроке",
            NotificationHelper.resolveMarkText(
                locale = Locale.forLanguageTag("ru"),
                testMarkText = "Оценка 9 за работу на уроке",
                todayLabel = "Сегодня",
                event = testMark
            )
        )
    }
}
