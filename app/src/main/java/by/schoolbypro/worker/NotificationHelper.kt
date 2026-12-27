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

object NotificationHelper {

    private const val TAG = "NotificationHelper"
    const val CHANNEL_ID = "school_grades_channel"
    private const val CHANNEL_GROUP_ID = "school_sync_group"
    const val NOTIFICATION_GROUP_MARKS = "by.schoolbypro.notification.MARKS"

    /** One notification is reused for every sync so marks never stack up. */
    private const val MARKS_NOTIFICATION_ID = 1001

    const val ACTION_OPEN_DIARY = "by.schoolbypro.action.OPEN_DIARY"
    const val EXTRA_TARGET_TAB = "extra_target_tab"
    const val TARGET_TAB_DIARY = "diary"

    fun createNotificationChannel(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Channel names are frozen at creation time by the system. Create only once
        // instead of rewriting them on every dispatch.
        if (notificationManager.getNotificationChannel(CHANNEL_ID) != null) return

        val group = NotificationChannelGroup(
            CHANNEL_GROUP_ID,
            context.getString(R.string.notif_group_name)
        )
        notificationManager.createNotificationChannelGroup(group)

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            this.group = CHANNEL_GROUP_ID
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(channel)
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

        // App-wide permission can still be granted when this channel or group is muted.
        val channel = notificationManager.getNotificationChannel(CHANNEL_ID) ?: return false
        if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && channel.group != null &&
            notificationManager.getNotificationChannelGroup(channel.group)?.isBlocked == true
        ) return false

        val firstMark = newMarks.first()
        val isTest = newMarks.size == 1 && firstMark.isTest
        val title = if (newMarks.size == 1) {
            context.getString(R.string.notif_single_mark_title, firstMark.subject, firstMark.markDisplay)
        } else {
            context.getString(R.string.notif_multi_mark_title, newMarks.size)
        }

        val todayLabel = context.getString(R.string.notif_today_default)
        fun lineFor(mark: NewMarkEvent): String =
            "${mark.dayLabel ?: todayLabel}: ${mark.subject} — ${mark.markDisplay}"

        val text = when {
            newMarks.size == 1 -> resolveSingleMarkText(
                isTest = isTest,
                testMarkText = context.getString(R.string.notif_test_mark_text),
                todayLabel = todayLabel,
                event = firstMark
            )
            else -> newMarks.take(3).joinToString(", ") { "${it.subject}: ${it.markDisplay}" }
        }

        val style: NotificationCompat.Style = if (newMarks.size == 1 || isTest) {
            NotificationCompat.BigTextStyle().bigText(text)
        } else {
            // `apply` cannot be used here: InboxStyle declares its own `apply(builder)`
            // member which shadows the Kotlin scope function.
            val inbox = NotificationCompat.InboxStyle()
            newMarks.take(6).forEach { inbox.addLine(lineFor(it)) }
            if (newMarks.size > 6) {
                inbox.setSummaryText("+${newMarks.size - 6}")
            }
            inbox
        }

        val openDiaryIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_DIARY
            putExtra(EXTRA_TARGET_TAB, TARGET_TAB_DIARY)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = PendingIntent.getActivity(context, MARKS_NOTIFICATION_ID, openDiaryIntent, pendingFlags)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_mark)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(style)
            .setGroup(NOTIFICATION_GROUP_MARKS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            // Every genuinely new batch must alert again even while the previous
            // notification still sits in the shade (same ID replaces content);
            // duplicate batches cannot occur because events come from a DB diff.
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        return try {
            notificationManager.notify(MARKS_NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException while posting marks notification", e)
            false
        }
    }

    /** Removes the marks notification, e.g. after logout. */
    fun clearMarkNotifications(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        notificationManager.cancel(MARKS_NOTIFICATION_ID)
    }

    /**
     * POST_NOTIFICATIONS is a runtime permission only on API 33+. On older releases the
     * permission does not exist and [ContextCompat.checkSelfPermission] reports it as denied,
     * so the check must be skipped there — the system notification toggle (see
     * [NotificationManagerCompat.areNotificationsEnabled]) is the only gate.
     */
    fun isNotificationPermissionGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (!isNotificationPermissionGranted(context)) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun sendTestNotification(context: Context): Boolean {
        val testMarks = listOf(
            NewMarkEvent(
                subject = context.getString(R.string.notif_test_subject),
                grade = 9,
                dayLabel = null,
                markDisplay = "9",
                isTest = true
            )
        )
        return showNewMarksNotification(context, testMarks)
    }

    internal fun resolveSingleMarkText(
        isTest: Boolean,
        testMarkText: String,
        todayLabel: String,
        event: NewMarkEvent
    ): String = if (isTest) {
        testMarkText
    } else {
        "${event.dayLabel ?: todayLabel}: ${event.subject} — ${event.markDisplay}"
    }
}
