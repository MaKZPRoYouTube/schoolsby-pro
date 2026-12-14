package by.schoolbypro.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages encrypted persistence of authentication credentials, active session cookies,
 * profile metadata (including student class), new-mark read state, and appearance/locale preferences.
 */
interface SessionStorage {
    val completedHomeworkKeysFlow: StateFlow<Set<String>>
    val unseenNewMarkKeysFlow: StateFlow<Set<String>>

    fun saveSession(
        subdomain: String,
        pupilId: String,
        pupilName: String?,
        schoolName: String?,
        sessionCookie: String?,
        csrfToken: String?
    )
    fun saveCookies(sessionCookie: String?, csrfToken: String?)
    fun saveProfileDetails(pupilName: String?, schoolName: String?, className: String?)
    fun getSubdomain(): String?
    fun getPupilId(): String?
    fun getPupilName(): String?
    fun getSchoolName(): String?
    fun getClassName(): String?
    fun getSessionCookie(): String?
    fun getCsrfToken(): String?
    fun hasSecureStorageError(): Boolean
    fun isLoggedIn(): Boolean
    fun setDemoMode(enabled: Boolean)
    fun isDemoMode(): Boolean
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

    @Volatile
    private var encryptedAvailable = true

    @Volatile
    private var inMemorySessionCookie: String? = null

    @Volatile
    private var inMemoryCsrfToken: String? = null

    private val setMutationLock = Any()

    private val prefs: SharedPreferences by lazy {
        createEncryptedPrefs(context) ?: run {
            encryptedAvailable = false
            context.getSharedPreferences(PREFS_FILE_NAME + "_ui", Context.MODE_PRIVATE)
        }
    }

    private val _completedHomeworkKeysFlow: MutableStateFlow<Set<String>> by lazy {
        MutableStateFlow(readStringSet(KEY_COMPLETED_HOMEWORK))
    }
    override val completedHomeworkKeysFlow: StateFlow<Set<String>>
        get() = _completedHomeworkKeysFlow.asStateFlow()

    private val _unseenNewMarkKeysFlow: MutableStateFlow<Set<String>> by lazy {
        MutableStateFlow(readStringSet(KEY_UNSEEN_NEW_MARKS))
    }
    override val unseenNewMarkKeysFlow: StateFlow<Set<String>>
        get() = _unseenNewMarkKeysFlow.asStateFlow()

    private fun readStringSet(key: String): Set<String> =
        prefs.getStringSet(key, emptySet())?.toSet() ?: emptySet()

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
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            // Attempt one clean re-creation if an older Keystore entry became invalid
            try {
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
            } catch (retryError: Throwable) {
                if (retryError is VirtualMachineError) throw retryError
                null
            }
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
        editor.putBoolean(KEY_IS_LOGGED_IN, subdomain.isNotBlank() && pupilId.isNotBlank())
        editor.apply()
    }

    override fun saveCookies(sessionCookie: String?, csrfToken: String?) {
        if (!sessionCookie.isNullOrBlank()) inMemorySessionCookie = sessionCookie
        if (!csrfToken.isNullOrBlank()) inMemoryCsrfToken = csrfToken

        // Ensure prefs lazy init runs so encryptedAvailable reflects real state
        val targetPrefs = prefs
        if (!encryptedAvailable) return
        if (sessionCookie.isNullOrBlank() && csrfToken.isNullOrBlank()) return

        val editor = targetPrefs.edit()
        if (!sessionCookie.isNullOrBlank()) editor.putString(KEY_SESSION_COOKIE, sessionCookie)
        if (!csrfToken.isNullOrBlank()) editor.putString(KEY_CSRF_TOKEN, csrfToken)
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

    override fun getSessionCookie(): String? {
        val targetPrefs = prefs
        return inMemorySessionCookie ?: if (encryptedAvailable) targetPrefs.getString(KEY_SESSION_COOKIE, null) else null
    }

    override fun getCsrfToken(): String? {
        val targetPrefs = prefs
        return inMemoryCsrfToken ?: if (encryptedAvailable) targetPrefs.getString(KEY_CSRF_TOKEN, null) else null
    }

    override fun hasSecureStorageError(): Boolean {
        prefs
        return !encryptedAvailable
    }

    override fun setDemoMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEMO_MODE, enabled).apply()
    }

    override fun isDemoMode(): Boolean = prefs.getBoolean(KEY_DEMO_MODE, false)

    override fun isLoggedIn(): Boolean {
        val hasAccount = prefs.getBoolean(KEY_IS_LOGGED_IN, false) &&
            !getSubdomain().isNullOrBlank() &&
            !getPupilId().isNullOrBlank()
        if (!hasAccount) return false
        if (isDemoMode()) return true
        return encryptedAvailable || !inMemorySessionCookie.isNullOrBlank()
    }

    override fun clearSession() {
        inMemorySessionCookie = null
        inMemoryCsrfToken = null
        synchronized(setMutationLock) {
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
                .remove(KEY_DEMO_MODE)
                .putBoolean(KEY_IS_LOGGED_IN, false)
                .apply()
            _completedHomeworkKeysFlow.value = emptySet()
            _unseenNewMarkKeysFlow.value = emptySet()
        }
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

    override fun getCompletedHomeworkKeys(): Set<String> = synchronized(setMutationLock) {
        readStringSet(KEY_COMPLETED_HOMEWORK)
    }

    override fun setHomeworkCompleted(lessonKey: String, completed: Boolean) {
        synchronized(setMutationLock) {
            val current = readStringSet(KEY_COMPLETED_HOMEWORK).toMutableSet()
            if (completed) {
                current.add(lessonKey)
            } else {
                current.remove(lessonKey)
            }
            val frozen = current.toSet()
            prefs.edit().putStringSet(KEY_COMPLETED_HOMEWORK, frozen).apply()
            _completedHomeworkKeysFlow.value = frozen
        }
    }

    override fun getUnseenNewMarkKeys(): Set<String> = synchronized(setMutationLock) {
        readStringSet(KEY_UNSEEN_NEW_MARKS)
    }

    override fun addUnseenNewMarkKeys(keys: Collection<String>) {
        if (keys.isEmpty()) return
        synchronized(setMutationLock) {
            val current = readStringSet(KEY_UNSEEN_NEW_MARKS).toMutableSet()
            if (current.addAll(keys)) {
                val frozen = current.toSet()
                prefs.edit().putStringSet(KEY_UNSEEN_NEW_MARKS, frozen).apply()
                _unseenNewMarkKeysFlow.value = frozen
            }
        }
    }

    override fun clearUnseenNewMarkKeys() {
        synchronized(setMutationLock) {
            prefs.edit().remove(KEY_UNSEEN_NEW_MARKS).apply()
            _unseenNewMarkKeysFlow.value = emptySet()
        }
    }

    override fun removeUnseenNewMarkKey(key: String) {
        synchronized(setMutationLock) {
            val current = readStringSet(KEY_UNSEEN_NEW_MARKS).toMutableSet()
            if (current.remove(key)) {
                val frozen = current.toSet()
                prefs.edit().putStringSet(KEY_UNSEEN_NEW_MARKS, frozen).apply()
                _unseenNewMarkKeysFlow.value = frozen
            }
        }
    }

    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        const val DEFAULT_ACCENT = "PANTONE_CLASSIC_BLUE"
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
        private const val KEY_DEMO_MODE = "is_demo_mode"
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
