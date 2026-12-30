package by.schoolbypro.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import by.schoolbypro.R
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.data.security.LANGUAGE_SYSTEM
import by.schoolbypro.domain.model.NewMarkEvent
import by.schoolbypro.formatDiaryDay
import by.schoolbypro.scholarLocale
import by.schoolbypro.ui.MainActivity
import java.util.Locale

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
        prepareChannel(context)
    }

    // Startup, a language change and WorkManager can race. Read the latest preference
    // under the same lock and use one resource configuration for the entire message.
    @Synchronized
    private fun prepareChannel(context: Context): Context {
        val app = context.applicationContext
        val language = (app as? SchoolByApplication)?.sessionStorage?.getLanguageCode() ?: LANGUAGE_SYSTEM
        val locale = app.resources.configuration.scholarLocale(language)
        val localized = app.createConfigurationContext(Configuration().apply { setLocale(locale) })
        val manager = app.getSystemService(NotificationManager::class.java)!!
        val name = localized.getString(R.string.notif_channel_name)
        val description = localized.getString(R.string.notif_channel_desc)
        val groupName = localized.getString(R.string.notif_group_name)
        val group = manager.notificationChannelGroups.firstOrNull { it.id == CHANNEL_GROUP_ID }
        // A new group object cannot carry the system-only blocked flag. Defer its
        // rename until the next registration after the user unblocks it.
        val blocked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && group?.isBlocked == true
        if (!blocked && group?.name != groupName) {
            manager.createNotificationChannelGroup(NotificationChannelGroup(CHANNEL_GROUP_ID, groupName))
        }

        // Re-register with the same IDs. Only change labels on an existing channel;
        // its importance, sound, vibration and the user's block must survive translation.
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null || existing.name != name || existing.description != description) {
            val channel = existing ?: NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
                this.group = CHANNEL_GROUP_ID
                enableVibration(false)
            }
            channel.name = name
            channel.description = description
            manager.createNotificationChannel(channel)
        }
        return localized
    }

    fun showNewMarksNotification(context: Context, newMarks: List<NewMarkEvent>): Boolean {
        if (newMarks.isEmpty()) return false
        return postMarks(prepareChannel(context), newMarks)
    }

    private fun postMarks(context: Context, newMarks: List<NewMarkEvent>): Boolean {
        if (!canPostNotifications(context)) {
            Log.d(TAG, "Skipping notification dispatch: notifications disabled or permission missing")
            return false
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false

        // App-wide permission can still be granted when this channel or group is muted.
        val channel = notificationManager.getNotificationChannel(CHANNEL_ID) ?: return false
        if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && channel.group != null &&
            notificationManager.getNotificationChannelGroup(channel.group)?.isBlocked == true
        ) return false

        val firstMark = newMarks.first()
        val title = if (newMarks.size == 1) {
            context.getString(R.string.notif_single_mark_title, firstMark.subject, firstMark.markDisplay)
        } else {
            context.getString(R.string.notif_multi_mark_title, newMarks.size)
        }

        val todayLabel = context.getString(R.string.notif_today_default)
        val testMarkText = context.getString(R.string.notif_test_mark_text)
        val locale = context.resources.configuration.locales[0]
        fun lineFor(mark: NewMarkEvent): String =
            resolveMarkText(mark, locale, todayLabel, testMarkText)

        val text = if (newMarks.size == 1) {
            lineFor(firstMark)
        } else {
            newMarks.take(3).joinToString(", ") { "${it.subject}: ${it.markDisplay}" }
        }

        val style: NotificationCompat.Style = if (newMarks.size == 1) {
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

        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_mark)
            .setContentTitle(context.getString(R.string.notif_private))
            .build()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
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
        val localized = prepareChannel(context)
        val testMarks = listOf(
            NewMarkEvent(
                subject = localized.getString(R.string.notif_test_subject),
                grade = 9,
                dayLabel = null,
                markDisplay = "9",
                isTest = true
            )
        )
        return postMarks(localized, testMarks)
    }

    internal fun resolveMarkText(
        event: NewMarkEvent,
        locale: Locale,
        todayLabel: String,
        testMarkText: String
    ): String {
        if (event.isTest) return testMarkText
        val day = formatDiaryDay(event.dateIso, event.dayLabel, locale) ?: todayLabel
        return "$day: ${event.subject} — ${event.markDisplay}"
    }
}
