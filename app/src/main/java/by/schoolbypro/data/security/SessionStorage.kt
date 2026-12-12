package by.schoolbypro.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Manages encrypted persistence of authentication credentials, active session cookies,
 * profile metadata (including student class), new-mark read state, and appearance/locale preferences.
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
    fun saveProfileDetails(pupilName: String?, schoolName: String?, className: String?)
    fun getSubdomain(): String?
    fun getPupilId(): String?
    fun getPupilName(): String?
    fun getSchoolName(): String?
    fun getClassName(): String?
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
    fun setAccentId(accentId: String)
    fun getAccentId(): String
    fun setMarkStyleId(styleId: String)
    fun getMarkStyleId(): String
    fun setPowerSavingEnabled(enabled: Boolean)
    fun isPowerSavingEnabled(): Boolean
    fun setLanguageCode(code: String)
    fun getLanguageCode(): String

    fun getCompletedHomeworkKeys(): Set<String>
    fun setHomeworkCompleted(lessonKey: String, completed: Boolean)

    fun getUnseenNewMarkKeys(): Set<String>
    fun addUnseenNewMarkKeys(keys: Collection<String>)
    fun clearUnseenNewMarkKeys()
    fun removeUnseenNewMarkKey(key: String)
}

class EncryptedSessionStorage(context: Context) : SessionStorage {

    private var encryptedAvailable = true

    @Volatile
    private var inMemorySessionCookie: String? = null

    @Volatile
    private var inMemoryCsrfToken: String? = null

    private val prefs: SharedPreferences by lazy {
        createEncryptedPrefs(context) ?: run {
            encryptedAvailable = false
            context.getSharedPreferences(PREFS_FILE_NAME + "_ui", Context.MODE_PRIVATE)
        }
    }

    private fun createEncryptedPrefs(context: Context): SharedPreferences? {
        return try {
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
        } catch (_: Exception) {
            // Attempt one clean re-creation if an older Keystore entry became invalid
            runCatching {
                context.deleteSharedPreferences(PREFS_FILE_NAME)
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
            }.getOrNull()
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
        if (!sessionCookie.isNullOrBlank()) inMemorySessionCookie = sessionCookie
        if (!csrfToken.isNullOrBlank()) inMemoryCsrfToken = csrfToken

        val editor = prefs.edit()
        if (subdomain.isNotBlank()) editor.putString(KEY_SUBDOMAIN, subdomain)
        if (pupilId.isNotBlank()) editor.putString(KEY_PUPIL_ID, pupilId)
        if (!pupilName.isNullOrBlank()) editor.putString(KEY_PUPIL_NAME, pupilName)
        if (!schoolName.isNullOrBlank()) editor.putString(KEY_SCHOOL_NAME, schoolName)
        if (encryptedAvailable) {
            if (!sessionCookie.isNullOrBlank()) editor.putString(KEY_SESSION_COOKIE, sessionCookie)
            if (!csrfToken.isNullOrBlank()) editor.putString(KEY_CSRF_TOKEN, csrfToken)
        }
        editor.putBoolean(KEY_IS_LOGGED_IN, true)
        editor.apply()
    }

    override fun saveProfileDetails(pupilName: String?, schoolName: String?, className: String?) {
        val editor = prefs.edit()
        if (!pupilName.isNullOrBlank()) editor.putString(KEY_PUPIL_NAME, pupilName)
        if (!schoolName.isNullOrBlank()) editor.putString(KEY_SCHOOL_NAME, schoolName)
        if (!className.isNullOrBlank()) editor.putString(KEY_CLASS_NAME, className)
        editor.apply()
    }

    override fun getSubdomain(): String? = prefs.getString(KEY_SUBDOMAIN, null)
    override fun getPupilId(): String? = prefs.getString(KEY_PUPIL_ID, null)
    override fun getPupilName(): String? = prefs.getString(KEY_PUPIL_NAME, null)
    override fun getSchoolName(): String? = prefs.getString(KEY_SCHOOL_NAME, null)
    override fun getClassName(): String? = prefs.getString(KEY_CLASS_NAME, null)

    override fun getSessionCookie(): String? =
        inMemorySessionCookie ?: if (encryptedAvailable) prefs.getString(KEY_SESSION_COOKIE, null) else null

    override fun getCsrfToken(): String? =
        inMemoryCsrfToken ?: if (encryptedAvailable) prefs.getString(KEY_CSRF_TOKEN, null) else null

    override fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false) && !getPupilId().isNullOrBlank()

    override fun clearSession() {
        inMemorySessionCookie = null
        inMemoryCsrfToken = null
        prefs.edit()
            .remove(KEY_SUBDOMAIN)
            .remove(KEY_PUPIL_ID)
            .remove(KEY_PUPIL_NAME)
            .remove(KEY_SCHOOL_NAME)
            .remove(KEY_CLASS_NAME)
            .remove(KEY_SESSION_COOKIE)
            .remove(KEY_CSRF_TOKEN)
            .remove(KEY_COMPLETED_HOMEWORK)
            .remove(KEY_UNSEEN_NEW_MARKS)
            .remove(KEY_LAST_SYNC)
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

    override fun setAccentId(accentId: String) {
        prefs.edit().putString(KEY_ACCENT_ID, accentId).apply()
    }

    override fun getAccentId(): String = prefs.getString(KEY_ACCENT_ID, DEFAULT_ACCENT) ?: DEFAULT_ACCENT

    override fun setMarkStyleId(styleId: String) {
        prefs.edit().putString(KEY_MARK_STYLE_ID, styleId).apply()
    }

    override fun getMarkStyleId(): String = prefs.getString(KEY_MARK_STYLE_ID, DEFAULT_MARK_STYLE) ?: DEFAULT_MARK_STYLE

    override fun setPowerSavingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_POWER_SAVING, enabled).apply()
    }

    override fun isPowerSavingEnabled(): Boolean = prefs.getBoolean(KEY_POWER_SAVING, false)

    override fun setLanguageCode(code: String) {
        prefs.edit().putString(KEY_LANGUAGE_CODE, code).apply()
    }

    override fun getLanguageCode(): String = prefs.getString(KEY_LANGUAGE_CODE, DEFAULT_LANGUAGE) ?: DEFAULT_LANGUAGE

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

    override fun getUnseenNewMarkKeys(): Set<String> =
        prefs.getStringSet(KEY_UNSEEN_NEW_MARKS, emptySet())?.toSet() ?: emptySet()

    override fun addUnseenNewMarkKeys(keys: Collection<String>) {
        if (keys.isEmpty()) return
        val current = getUnseenNewMarkKeys().toMutableSet()
        current.addAll(keys)
        prefs.edit().putStringSet(KEY_UNSEEN_NEW_MARKS, current).apply()
    }

    override fun clearUnseenNewMarkKeys() {
        prefs.edit().remove(KEY_UNSEEN_NEW_MARKS).apply()
    }

    override fun removeUnseenNewMarkKey(key: String) {
        val current = getUnseenNewMarkKeys().toMutableSet()
        if (current.remove(key)) {
            prefs.edit().putStringSet(KEY_UNSEEN_NEW_MARKS, current).apply()
        }
    }

    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        const val DEFAULT_ACCENT = "AZURE"
        const val DEFAULT_MARK_STYLE = "GLASS_SQUIRCLE"
        const val DEFAULT_LANGUAGE = "ru"

        private const val PREFS_FILE_NAME = "schools_by_encrypted_session"
        private const val KEY_SUBDOMAIN = "subdomain"
        private const val KEY_PUPIL_ID = "pupil_id"
        private const val KEY_PUPIL_NAME = "pupil_name"
        private const val KEY_SCHOOL_NAME = "school_name"
        private const val KEY_CLASS_NAME = "class_name"
        private const val KEY_SESSION_COOKIE = "session_cookie"
        private const val KEY_CSRF_TOKEN = "csrf_token"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_AUTO_SYNC = "auto_sync"
        private const val KEY_SYNC_INTERVAL = "sync_interval"
        private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ACCENT_ID = "accent_id"
        private const val KEY_MARK_STYLE_ID = "mark_style_id"
        private const val KEY_POWER_SAVING = "power_saving"
        private const val KEY_LANGUAGE_CODE = "language_code"
        private const val KEY_COMPLETED_HOMEWORK = "completed_homework_keys"
        private const val KEY_UNSEEN_NEW_MARKS = "unseen_new_mark_keys"
    }
}
