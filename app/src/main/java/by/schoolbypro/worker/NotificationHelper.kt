package by.schoolbypro.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import by.schoolbypro.R
import by.schoolbypro.domain.model.NewMarkEvent

object NotificationHelper {

    const val CHANNEL_ID = "school_grades_channel"
    private const val CHANNEL_NAME = "Отметки и Дневник"
    private const val CHANNEL_DESC = "Уведомления о новых отметках и предстоящих контрольных"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                enableVibration(true)
            }
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showNewMarksNotification(context: Context, newMarks: List<NewMarkEvent>) {
        if (newMarks.isEmpty()) return

        createNotificationChannel(context)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val title = if (newMarks.size == 1) {
            "Новая отметка: ${newMarks.first().subject} — ${newMarks.first().grade}!"
        } else {
            "Выставлено новых отметок: ${newMarks.size}"
        }

        val text = if (newMarks.size == 1) {
            val mark = newMarks.first()
            "${mark.dayLabel ?: "Сегодня"}: ${mark.grade} по предмету ${mark.subject}"
        } else {
            newMarks.joinToString(", ") { "${it.subject}: ${it.grade}" }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.star_big_on)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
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
                dayLabel = "Сегодня"
            )
        )
        showNewMarksNotification(context, testMarks)
    }
}
