package by.schoolbypro.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import by.schoolbypro.domain.model.NewMarkEvent
import java.util.concurrent.atomic.AtomicInteger

object NotificationHelper {

    private const val TAG = "NotificationHelper"
    private val notificationIdGenerator = AtomicInteger(1000)
    const val CHANNEL_ID = "school_grades_channel"
    private const val CHANNEL_NAME = "Отметки и Дневник"
    private const val CHANNEL_DESC = "Уведомления о новых отметках и предстоящих контрольных"
    private const val CHANNEL_GROUP_ID = "school_sync_group"
    private const val CHANNEL_GROUP_NAME = "Обновления дневника"
    const val NOTIFICATION_GROUP_MARKS = "by.schoolbypro.notification.MARKS"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val group = NotificationChannelGroup(CHANNEL_GROUP_ID, CHANNEL_GROUP_NAME)
            notificationManager.createNotificationChannelGroup(group)

            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                this.group = CHANNEL_GROUP_ID
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showNewMarksNotification(context: Context, newMarks: List<NewMarkEvent>) {
        if (newMarks.isEmpty()) return
        if (!canPostNotifications(context)) {
            Log.d(TAG, "Skipping notification dispatch: notifications disabled or permission missing")
            return
        }

        createNotificationChannel(context)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val title = if (newMarks.size == 1) {
            "Новая отметка: ${newMarks.first().subject} — ${newMarks.first().markDisplay}!"
        } else {
            "Выставлено новых отметок: ${newMarks.size}"
        }

        val text = if (newMarks.size == 1) {
            val mark = newMarks.first()
            "${mark.dayLabel ?: "Сегодня"}: ${mark.markDisplay} по предмету ${mark.subject}"
        } else {
            newMarks.joinToString(", ") { "${it.subject}: ${it.markDisplay}" }
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentIntent = launchIntent?.let { intent ->
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            PendingIntent.getActivity(context, 0, intent, flags)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.star_big_on)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setGroup(NOTIFICATION_GROUP_MARKS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        if (contentIntent != null) {
            builder.setContentIntent(contentIntent)
        }

        try {
            notificationManager.notify(notificationIdGenerator.incrementAndGet(), builder.build())
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException while posting marks notification", e)
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun sendTestNotification(context: Context) {
        val testMarks = listOf(
            NewMarkEvent(
                subject = "Математика",
                grade = 10,
                dayLabel = "Сегодня",
                markDisplay = "10"
            )
        )
        showNewMarksNotification(context, testMarks)
    }
}
