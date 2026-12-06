package by.schoolbypro.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Manages encrypted persistence of authentication credentials and active session cookies
 * using Android Keystore (AES-256-GCM).
 */
interface SessionStorage {
    fun saveSession(
        subdomain: String,
        pupilId: String,
        pupilName: String?,
        schoolName: String?,
        sessionCookie: String?,
        csrfToken: String?
    )
    fun getSubdomain(): String?
    fun getPupilId(): String?
    fun getPupilName(): String?
    fun getSchoolName(): String?
    fun getSessionCookie(): String?
    fun getCsrfToken(): String?
    fun isLoggedIn(): Boolean
    fun clearSession()
    
    fun setAutoSyncEnabled(enabled: Boolean)
    fun isAutoSyncEnabled(): Boolean
    fun setSyncIntervalMinutes(minutes: Int)
    fun getSyncIntervalMinutes(): Int
    fun setLastSyncTimestamp(timestamp: Long)
    fun getLastSyncTimestamp(): Long

    fun setThemeMode(mode: Int)
    fun getThemeMode(): Int

    fun getCompletedHomeworkKeys(): Set<String>
    fun setHomeworkCompleted(lessonKey: String, completed: Boolean)
}

class EncryptedSessionStorage(context: Context) : SessionStorage {

    private val prefs: SharedPreferences by lazy {
        try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                context,
                PREFS_FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            // Fallback for emulator or device Keystore corruption
            context.getSharedPreferences(PREFS_FILE_NAME + "_fallback", Context.MODE_PRIVATE)
        }
    }

    override fun saveSession(
        subdomain: String,
        pupilId: String,
        pupilName: String?,
        schoolName: String?,
        sessionCookie: String?,
        csrfToken: String?
    ) {
        val editor = prefs.edit()
        if (subdomain.isNotBlank()) editor.putString(KEY_SUBDOMAIN, subdomain)
        if (pupilId.isNotBlank()) editor.putString(KEY_PUPIL_ID, pupilId)
        if (!pupilName.isNullOrBlank()) editor.putString(KEY_PUPIL_NAME, pupilName)
        if (!schoolName.isNullOrBlank()) editor.putString(KEY_SCHOOL_NAME, schoolName)
        if (!sessionCookie.isNullOrBlank()) editor.putString(KEY_SESSION_COOKIE, sessionCookie)
        if (!csrfToken.isNullOrBlank()) editor.putString(KEY_CSRF_TOKEN, csrfToken)
        editor.putBoolean(KEY_IS_LOGGED_IN, true)
        editor.apply()
    }

    override fun getSubdomain(): String? = prefs.getString(KEY_SUBDOMAIN, null)
    override fun getPupilId(): String? = prefs.getString(KEY_PUPIL_ID, null)
    override fun getPupilName(): String? = prefs.getString(KEY_PUPIL_NAME, null)
    override fun getSchoolName(): String? = prefs.getString(KEY_SCHOOL_NAME, null)
    override fun getSessionCookie(): String? = prefs.getString(KEY_SESSION_COOKIE, null)
    override fun getCsrfToken(): String? = prefs.getString(KEY_CSRF_TOKEN, null)
    override fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false) && !getPupilId().isNullOrBlank()

    override fun clearSession() {
        prefs.edit()
            .remove(KEY_SUBDOMAIN)
            .remove(KEY_PUPIL_ID)
            .remove(KEY_PUPIL_NAME)
            .remove(KEY_SCHOOL_NAME)
            .remove(KEY_SESSION_COOKIE)
            .remove(KEY_CSRF_TOKEN)
            .remove(KEY_COMPLETED_HOMEWORK)
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .apply()
    }

    override fun setAutoSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
    }

    override fun isAutoSyncEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SYNC, true)

    override fun setSyncIntervalMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_SYNC_INTERVAL, minutes).apply()
    }

    override fun getSyncIntervalMinutes(): Int = prefs.getInt(KEY_SYNC_INTERVAL, 15)

    override fun setLastSyncTimestamp(timestamp: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC, timestamp).apply()
    }

    override fun getLastSyncTimestamp(): Long = prefs.getLong(KEY_LAST_SYNC, 0L)

    override fun setThemeMode(mode: Int) {
        prefs.edit().putInt(KEY_THEME_MODE, mode).apply()
    }

    override fun getThemeMode(): Int = prefs.getInt(KEY_THEME_MODE, THEME_SYSTEM)

    override fun getCompletedHomeworkKeys(): Set<String> =
        prefs.getStringSet(KEY_COMPLETED_HOMEWORK, emptySet())?.toSet() ?: emptySet()

    override fun setHomeworkCompleted(lessonKey: String, completed: Boolean) {
        val current = getCompletedHomeworkKeys().toMutableSet()
        if (completed) {
            current.add(lessonKey)
        } else {
            current.remove(lessonKey)
        }
        prefs.edit().putStringSet(KEY_COMPLETED_HOMEWORK, current).apply()
    }

    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        private const val PREFS_FILE_NAME = "schools_by_encrypted_session"
        private const val KEY_SUBDOMAIN = "subdomain"
        private const val KEY_PUPIL_ID = "pupil_id"
        private const val KEY_PUPIL_NAME = "pupil_name"
        private const val KEY_SCHOOL_NAME = "school_name"
        private const val KEY_SESSION_COOKIE = "session_cookie"
        private const val KEY_CSRF_TOKEN = "csrf_token"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_AUTO_SYNC = "auto_sync"
        private const val KEY_SYNC_INTERVAL = "sync_interval"
        private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_COMPLETED_HOMEWORK = "completed_homework_keys"
    }
}
