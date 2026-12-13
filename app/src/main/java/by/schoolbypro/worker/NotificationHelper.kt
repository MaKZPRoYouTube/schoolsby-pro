package by.schoolbypro.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import by.schoolbypro.R
import by.schoolbypro.domain.model.NewMarkEvent
import by.schoolbypro.ui.MainActivity
import java.util.concurrent.atomic.AtomicInteger

object NotificationHelper {

    private const val TAG = "NotificationHelper"
    private val notificationIdGenerator = AtomicInteger(1000)
    const val CHANNEL_ID = "school_grades_channel"
    private const val CHANNEL_GROUP_ID = "school_sync_group"
    const val NOTIFICATION_GROUP_MARKS = "by.schoolbypro.notification.MARKS"

    const val ACTION_OPEN_DIARY = "by.schoolbypro.action.OPEN_DIARY"
    const val EXTRA_TARGET_TAB = "extra_target_tab"
    const val TARGET_TAB_DIARY = "diary"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val group = NotificationChannelGroup(
                CHANNEL_GROUP_ID,
                context.getString(R.string.notif_group_name)
            )
            notificationManager.createNotificationChannelGroup(group)

            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                importance
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                this.group = CHANNEL_GROUP_ID
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showNewMarksNotification(context: Context, newMarks: List<NewMarkEvent>): Boolean {
        if (newMarks.isEmpty()) return false
        if (!canPostNotifications(context)) {
            Log.d(TAG, "Skipping notification dispatch: notifications disabled or permission missing")
            return false
        }

        createNotificationChannel(context)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false

        val firstMark = newMarks.first()
        val title = if (newMarks.size == 1) {
            context.getString(R.string.notif_single_mark_title, firstMark.subject, firstMark.markDisplay)
        } else {
            context.getString(R.string.notif_multi_mark_title, newMarks.size)
        }

        val todayLabel = context.getString(R.string.notif_today_default)
        val text = if (newMarks.size == 1) {
            if (firstMark.dayLabel == null && firstMark.markDisplay == "9") {
                context.getString(R.string.notif_test_mark_text)
            } else {
                "${firstMark.dayLabel ?: todayLabel}: ${firstMark.subject} — ${firstMark.markDisplay}"
            }
        } else {
            newMarks.joinToString(", ") { "${it.subject}: ${it.markDisplay}" }
        }

        val notificationId = notificationIdGenerator.incrementAndGet()
        val openDiaryIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_DIARY
            putExtra(EXTRA_TARGET_TAB, TARGET_TAB_DIARY)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val contentIntent = PendingIntent.getActivity(context, notificationId, openDiaryIntent, flags)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_mark)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setGroup(NOTIFICATION_GROUP_MARKS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        return try {
            notificationManager.notify(notificationId, builder.build())
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException while posting marks notification", e)
            false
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

    fun sendTestNotification(context: Context): Boolean {
        val testMarks = listOf(
            NewMarkEvent(
                subject = context.getString(R.string.notif_test_subject),
                grade = 9,
                dayLabel = null,
                markDisplay = "9"
            )
        )
        return showNewMarksNotification(context, testMarks)
    }
}
