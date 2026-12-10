package by.schoolbypro.worker

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import by.schoolbypro.domain.model.NewMarkEvent

object NotificationHelper {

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

        createNotificationChannel(context)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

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

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.star_big_on)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setGroup(NOTIFICATION_GROUP_MARKS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(System.currentTimeMillis().toInt(), notification)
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
