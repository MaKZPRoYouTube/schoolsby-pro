package by.schoolbypro.worker

import android.Manifest
import android.app.Notification
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.data.security.LANGUAGE_SYSTEM
import by.schoolbypro.domain.model.NewMarkEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35], qualifiers = "en-rGB")
class NotificationLanguageTest {
    private val app: SchoolByApplication get() = ApplicationProvider.getApplicationContext()
    private val manager get() = app.getSystemService(NotificationManager::class.java)!!
    private val extras get() = manager.activeNotifications.single().notification.extras

    @Before
    fun enableNotifications() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun `background dispatch uses the saved language without launching an activity`() {
        app.sessionStorage.setLanguageCode("be")
        val marks = listOf(NewMarkEvent("Фізіка", 8, null))
        assertTrue(NotificationHelper.showNewMarksNotification(app, marks))
        assertEquals("Новая адзнака: Фізіка (8)", extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals("Сёння: Фізіка — 8", extras.getCharSequence(Notification.EXTRA_TEXT))

        val batch = marks + NewMarkEvent("Алгебра", 10, "12.03")
        assertTrue(NotificationHelper.showNewMarksNotification(app, batch))
        assertEquals("Новыя адзнакі (2)", extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals(listOf("Сёння: Фізіка — 8", "12.03: Алгебра — 10"),
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.toList())
        assertEquals("en", app.resources.configuration.locales[0].language)
    }

    @Test
    fun `single and grouped marks use the lesson date and retain old labels when needed`() {
        val mark = NewMarkEvent("Physics", 9, "Понедельник, 7", markDisplay = "9/8", dateIso = "2026-09-07")
        assertTrue(NotificationHelper.showNewMarksNotification(app, listOf(mark)))
        assertEquals("Monday, 7 September: Physics — 9/8", extras.getCharSequence(Notification.EXTRA_TEXT))

        app.sessionStorage.setLanguageCode("ru")
        val legacyMark = NewMarkEvent("Алгебра", 10, "Вторник", dateIso = "2026-02-30")
        assertTrue(NotificationHelper.showNewMarksNotification(app, listOf(mark, legacyMark)))
        assertEquals(listOf("Понедельник, 7 сентября: Physics — 9/8", "Вторник: Алгебра — 10"),
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.toList())
    }

    @Test
    @Config(sdk = [35])
    fun `changing language cannot reenable a group muted in Android settings`() {
        NotificationHelper.createNotificationChannel(app)
        val groupId = manager.getNotificationChannel(NotificationHelper.CHANNEL_ID).group
        val group = manager.getNotificationChannelGroup(groupId)
        // Only the system settings can set this flag. Simulate that action in Robolectric.
        fun setBlocked(blocked: Boolean) {
            NotificationChannelGroup::class.java.getMethod("setBlocked", Boolean::class.javaPrimitiveType)
                .invoke(group, blocked)
            manager.createNotificationChannelGroup(group)
        }
        setBlocked(true)
        assertTrue(manager.getNotificationChannelGroup(groupId).isBlocked)

        app.sessionStorage.setLanguageCode("ru")
        NotificationHelper.createNotificationChannel(app)
        assertTrue(manager.getNotificationChannelGroup(groupId).isBlocked)
        assertFalse(NotificationHelper.sendTestNotification(app))
        assertFalse(NotificationHelper.showNewMarksNotification(app, listOf(NewMarkEvent("Физика", 8, null))))
        assertTrue(manager.activeNotifications.isEmpty())

        setBlocked(false)
        assertTrue(NotificationHelper.sendTestNotification(app))
        assertEquals("Школьные уведомления", manager.getNotificationChannelGroup(groupId).name)
    }

    @Test
    fun `test message and existing channel follow language switches and return to system`() {
        NotificationHelper.createNotificationChannel(app)
        val original = manager.getNotificationChannel(NotificationHelper.CHANNEL_ID)
        assertEquals("New Marks", original.name)
        app.sessionStorage.setLanguageCode("ru")
        assertTrue(NotificationHelper.sendTestNotification(app))
        assertEquals("Новая отметка: Математика (9)", extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals("Оценка 9 за работу на уроке", extras.getCharSequence(Notification.EXTRA_TEXT))
        val translated = manager.getNotificationChannel(original.id)
        assertEquals("Новые отметки", translated.name)
        assertEquals("Уведомления о новых оценках из электронного дневника", translated.description)
        assertEquals(original.group, translated.group)
        assertEquals("Школьные уведомления", manager.notificationChannelGroups.single { it.id == original.group }.name)

        app.sessionStorage.setLanguageCode(LANGUAGE_SYSTEM)
        assertTrue(NotificationHelper.sendTestNotification(app))
        assertEquals("New mark: Mathematics (9)", extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals("New Marks", manager.getNotificationChannel(original.id).name)
        assertEquals("School Notifications", manager.notificationChannelGroups.single { it.id == original.group }.name)
    }
}
