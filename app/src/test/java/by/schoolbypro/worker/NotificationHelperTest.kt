package by.schoolbypro.worker

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import by.schoolbypro.domain.model.NewMarkEvent
import by.schoolbypro.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NotificationHelperTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val manager get() = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Test
    fun `permission denial and disabled app notifications prevent posting`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(NotificationHelper.sendTestNotification(app))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(manager).setNotificationsEnabled(false)
        assertFalse(NotificationHelper.sendTestNotification(app))
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test
    @Config(sdk = [26, 35])
    fun `disabled marks channel does not report a successful test`() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        manager.createNotificationChannel(NotificationChannel(
            NotificationHelper.CHANNEL_ID, "Marks", NotificationManager.IMPORTANCE_NONE
        ))
        assertTrue(NotificationHelper.isNotificationPermissionGranted(app))
        assertFalse(NotificationHelper.sendTestNotification(app))
        assertEquals(NotificationManager.IMPORTANCE_NONE,
            manager.getNotificationChannel(NotificationHelper.CHANNEL_ID).importance)
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test
    @Config(sdk = [26, 35], qualifiers = "en")
    fun `updating the channel label preserves sound vibration and importance`() {
        val channel = NotificationChannel(NotificationHelper.CHANNEL_ID, "Новые отметки", NotificationManager.IMPORTANCE_LOW)
        channel.enableVibration(true)
        channel.setSound(null, null)
        manager.createNotificationChannel(channel)

        NotificationHelper.createNotificationChannel(app)
        val updated = manager.getNotificationChannel(channel.id)
        assertEquals("New Marks", updated.name)
        assertEquals(NotificationManager.IMPORTANCE_LOW, updated.importance)
        assertTrue(updated.shouldVibrate())
        assertEquals(null, updated.sound)
    }

    @Test
    @Config(sdk = [26, 35])
    fun `new batches replace the prior notification and open the diary`() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(NotificationHelper.showNewMarksNotification(app, emptyList()))
        assertTrue(NotificationHelper.sendTestNotification(app))
        val firstId = manager.activeNotifications.single().id
        val marks = listOf(NewMarkEvent("Math", 9, null), NewMarkEvent("Physics", 8, null))
        assertTrue(NotificationHelper.showNewMarksNotification(app, marks))
        val latest = manager.activeNotifications.single()
        assertEquals(firstId, latest.id)
        val intent = shadowOf(latest.notification.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(NotificationHelper.ACTION_OPEN_DIARY, intent.action)
        assertEquals(NotificationHelper.TARGET_TAB_DIARY, intent.getStringExtra(NotificationHelper.EXTRA_TARGET_TAB))
        NotificationHelper.clearMarkNotifications(app)
        assertTrue(manager.activeNotifications.isEmpty())
    }
}
