@file:Suppress("DEPRECATION")

package by.schoolbypro.data.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Sentinel value meaning "follow the device locale". */
const val LANGUAGE_SYSTEM = "system"

/**
 * Manages encrypted persistence of authentication credentials, active session cookies,
 * profile metadata (including student class), new-mark read state, and appearance/locale preferences.
 *
 * Security model: everything tied to the account (subdomain, pupil id, names, cookies,
 * homework/new-mark state) is persisted only through [EncryptedSharedPreferences]. If the
 * encrypted store cannot be opened, the app fails closed: account data lives in memory for
 * the current process only and the user has to sign in again after a restart. Nothing
 * sensitive is ever written to a plaintext fallback file.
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

    /** Drops only the credentials; the account and its local data stay for the next sign-in. */
    fun expireSession() = Unit

    /** Forgets homework checkmarks, used when a different pupil signs in. */
    fun clearCompletedHomework() = Unit

    /**
     * Snapshot of every portal cookie the network layer holds (including anti-bot
     * clearance tokens). Keeping them across process death is what stops the app from
     * asking for a captcha on each cold start.
     */
    fun savePersistedCookies(serialized: String?) {}

    /** @see savePersistedCookies */
    fun getPersistedCookies(): String? = null

    fun setAutoSyncEnabled(enabled: Boolean)
    fun isAutoSyncEnabled(): Boolean
    fun setSyncIntervalMinutes(minutes: Int)
    fun getSyncIntervalMinutes(): Int
    fun setLastSyncTimestamp(timestamp: Long)
    fun getLastSyncTimestamp(): Long

    /**
     * Background sync pauses network attempts until this epoch-ms after a captcha
     * challenge or expired session, instead of retrying on every worker run.
     * Cleared by any successful sync. Default no-op for lightweight test doubles.
     */
    fun setVerificationPauseUntil(timestamp: Long) {}

    fun getVerificationPauseUntil(): Long = 0L

    fun clearVerificationPause() {}

    fun setThemeMode(mode: Int)
    fun getThemeMode(): Int
    fun setAccentId(accentId: String)
    fun getAccentId(): String
    fun setMarkStyleId(styleId: String)
    fun getMarkStyleId(): String
    fun setPowerSavingEnabled(enabled: Boolean)
    fun isPowerSavingEnabled(): Boolean
    fun setReduceTransparency(enabled: Boolean)
    fun isReduceTransparencyEnabled(): Boolean
    fun setIncreaseContrast(enabled: Boolean)
    fun isIncreaseContrastEnabled(): Boolean
    fun setGlassClarity(value: Float)
    fun getGlassClarity(): Float
    fun setLanguageCode(code: String)
    fun getLanguageCode(): String

    fun getCompletedHomeworkKeys(): Set<String>
    fun setHomeworkCompleted(lessonKey: String, completed: Boolean)

    fun getUnseenNewMarkKeys(): Set<String>
    fun addUnseenNewMarkKeys(keys: Collection<String>)
    fun clearUnseenNewMarkKeys()
    fun removeUnseenNewMarkKey(key: String)

    fun hasAskedNotificationPermission(): Boolean
    fun setNotificationPermissionAsked()
}

// Pupil numbers are local to a school. DNS names are case-insensitive.
internal fun SessionStorage.matchesAccount(subdomain: String, pupilId: String): Boolean =
    getPupilId() == pupilId && subdomain.equals(getSubdomain(), ignoreCase = true)

class EncryptedSessionStorage(context: Context) : SessionStorage {

    private val appContext = context.applicationContext

    @Volatile
    private var encryptedAvailable = true

    // Account data kept in memory for the current process. Used when the encrypted
    // store is unavailable, and as a fast path while it is.
    @Volatile private var inMemorySubdomain: String? = null
    @Volatile private var inMemoryPupilId: String? = null
    @Volatile private var inMemoryPupilName: String? = null
    @Volatile private var inMemorySchoolName: String? = null
    @Volatile private var inMemoryClassName: String? = null
    @Volatile private var inMemorySessionCookie: String? = null
    @Volatile private var inMemoryCsrfToken: String? = null
    @Volatile private var inMemoryPersistedCookies: String? = null
    @Volatile private var confirmedLogin: Boolean? = null
    @Volatile private var temporaryDemoMode = false
    @Volatile private var temporaryLastSync = 0L
    @Volatile private var temporaryVerificationPause = 0L

    private val setMutationLock = Any()

    /**
     * Encrypted preferences when available. The fallback file stores only non-sensitive
     * preferences (theme, language, sync settings) and is never used for account data.
     */
    private val prefs: SharedPreferences by lazy {
        createEncryptedPrefs(appContext) ?: run {
            Log.w(TAG, "Encrypted storage unavailable; account data will not be persisted")
            encryptedAvailable = false
            appContext.getSharedPreferences(PREFS_FILE_NAME + "_ui", Context.MODE_PRIVATE)
        }
    }

    // Stored Lazy handles let clearSession() reset the flows without forcing their
    // (disk-touching) initialisation when nobody ever observed them.
    private val completedHomeworkKeysFlowLazy = lazy {
        MutableStateFlow(readSecureStringSet(KEY_COMPLETED_HOMEWORK))
    }
    private val _completedHomeworkKeysFlow: MutableStateFlow<Set<String>> by completedHomeworkKeysFlowLazy
    override val completedHomeworkKeysFlow: StateFlow<Set<String>>
        get() = _completedHomeworkKeysFlow.asStateFlow()

    private val unseenNewMarkKeysFlowLazy = lazy {
        MutableStateFlow(readSecureStringSet(KEY_UNSEEN_NEW_MARKS))
    }
    private val _unseenNewMarkKeysFlow: MutableStateFlow<Set<String>> by unseenNewMarkKeysFlowLazy
    override val unseenNewMarkKeysFlow: StateFlow<Set<String>>
        get() = _unseenNewMarkKeysFlow.asStateFlow()

    /** Returns the underlying preferences only when they are actually encrypted. */
    private fun securePrefsOrNull(): SharedPreferences? {
        val target = prefs // triggers lazy initialisation, may flip encryptedAvailable
        return if (encryptedAvailable) target else null
    }

    private fun readSecureStringSet(key: String): Set<String> =
        securePrefsOrNull()?.getStringSet(key, emptySet())?.toSet() ?: emptySet()

    /**
     * Current value of a string-set key. With encrypted storage available the
     * persisted set is authoritative; in memory-only mode (encrypted store
     * unavailable) the flow is the only source of truth, so mutations must
     * accumulate on top of it instead of restarting from an empty set on
     * every call — otherwise only the last added key would survive.
     * Callers hold [setMutationLock]; the lazy check therefore needs no
     * extra synchronisation against concurrent mutation.
     */
    private fun currentStringSet(key: String, memory: Lazy<MutableStateFlow<Set<String>>>): Set<String> =
        when {
            securePrefsOrNull() != null -> readSecureStringSet(key)
            memory.isInitialized() -> memory.value.value
            else -> emptySet()
        }

    @Suppress("DEPRECATION") // EncryptedSharedPreferences is deprecated but still the supported 1.x API.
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
        } catch (e: Exception) {
            // Do not delete the encrypted file: a transient Keystore error must not wipe
            // the user's cached session. Degrade to memory-only storage instead.
            Log.w(TAG, "Unable to open encrypted preferences", e)
            null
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
        // A partial login response may reuse details only for this exact account.
        val hasAccount = subdomain.isNotBlank() && pupilId.isNotBlank()
        val accountChanged = hasAccount && !matchesAccount(subdomain, pupilId)
        if (accountChanged) {
            inMemoryPupilName = null
            inMemorySchoolName = null
            inMemoryClassName = null
        }
        if (subdomain.isNotBlank()) inMemorySubdomain = subdomain
        if (pupilId.isNotBlank()) inMemoryPupilId = pupilId
        if (!pupilName.isNullOrBlank()) inMemoryPupilName = pupilName
        if (!schoolName.isNullOrBlank()) inMemorySchoolName = schoolName
        if (!sessionCookie.isNullOrBlank()) inMemorySessionCookie = sessionCookie
        if (!csrfToken.isNullOrBlank()) inMemoryCsrfToken = csrfToken

        securePrefsOrNull()?.edit {
            if (accountChanged) {
                remove(KEY_PUPIL_NAME)
                remove(KEY_SCHOOL_NAME)
                remove(KEY_CLASS_NAME)
            }
            if (hasAccount) {
                putString(KEY_SUBDOMAIN, subdomain)
                putString(KEY_PUPIL_ID, pupilId)
                putBoolean(KEY_IS_LOGGED_IN, true)
            }
            if (!pupilName.isNullOrBlank()) putString(KEY_PUPIL_NAME, pupilName)
            if (!schoolName.isNullOrBlank()) putString(KEY_SCHOOL_NAME, schoolName)
            if (!sessionCookie.isNullOrBlank()) putString(KEY_SESSION_COOKIE, sessionCookie)
            if (!csrfToken.isNullOrBlank()) putString(KEY_CSRF_TOKEN, csrfToken)
        }
        if (hasAccount) confirmedLogin = true
    }

    override fun saveCookies(sessionCookie: String?, csrfToken: String?) {
        if (!sessionCookie.isNullOrBlank()) inMemorySessionCookie = sessionCookie
        if (!csrfToken.isNullOrBlank()) inMemoryCsrfToken = csrfToken
        if (sessionCookie.isNullOrBlank() && csrfToken.isNullOrBlank()) return

        securePrefsOrNull()?.edit {
            if (!sessionCookie.isNullOrBlank()) putString(KEY_SESSION_COOKIE, sessionCookie)
            if (!csrfToken.isNullOrBlank()) putString(KEY_CSRF_TOKEN, csrfToken)
        }
    }

    override fun savePersistedCookies(serialized: String?) {
        inMemoryPersistedCookies = serialized
        securePrefsOrNull()?.edit {
            if (serialized.isNullOrBlank()) remove(KEY_PERSISTED_COOKIES)
            else putString(KEY_PERSISTED_COOKIES, serialized)
        }
    }

    override fun getPersistedCookies(): String? =
        inMemoryPersistedCookies ?: securePrefsOrNull()?.getString(KEY_PERSISTED_COOKIES, null)

    override fun saveProfileDetails(pupilName: String?, schoolName: String?, className: String?) {
        if (!pupilName.isNullOrBlank()) inMemoryPupilName = pupilName
        if (!schoolName.isNullOrBlank()) inMemorySchoolName = schoolName
        if (!className.isNullOrBlank()) inMemoryClassName = className

        securePrefsOrNull()?.edit {
            if (!pupilName.isNullOrBlank()) putString(KEY_PUPIL_NAME, pupilName)
            if (!schoolName.isNullOrBlank()) putString(KEY_SCHOOL_NAME, schoolName)
            if (!className.isNullOrBlank()) putString(KEY_CLASS_NAME, className)
        }
    }

    override fun getSubdomain(): String? =
        inMemorySubdomain ?: securePrefsOrNull()?.getString(KEY_SUBDOMAIN, null)

    override fun getPupilId(): String? =
        inMemoryPupilId ?: securePrefsOrNull()?.getString(KEY_PUPIL_ID, null)

    override fun getPupilName(): String? =
        inMemoryPupilName ?: securePrefsOrNull()?.getString(KEY_PUPIL_NAME, null)

    override fun getSchoolName(): String? =
        inMemorySchoolName ?: securePrefsOrNull()?.getString(KEY_SCHOOL_NAME, null)

    override fun getClassName(): String? =
        inMemoryClassName ?: securePrefsOrNull()?.getString(KEY_CLASS_NAME, null)

    override fun getSessionCookie(): String? =
        inMemorySessionCookie ?: securePrefsOrNull()?.getString(KEY_SESSION_COOKIE, null)

    override fun getCsrfToken(): String? =
        inMemoryCsrfToken ?: securePrefsOrNull()?.getString(KEY_CSRF_TOKEN, null)

    override fun hasSecureStorageError(): Boolean {
        prefs
        return !encryptedAvailable
    }

    override fun setDemoMode(enabled: Boolean) {
        securePrefsOrNull()?.edit { putBoolean(KEY_DEMO_MODE, enabled) }
            ?: run { temporaryDemoMode = enabled }
    }

    override fun isDemoMode(): Boolean =
        securePrefsOrNull()?.getBoolean(KEY_DEMO_MODE, false) ?: temporaryDemoMode

    override fun isLoggedIn(): Boolean {
        // The portal can set cookies before it confirms a pupil. Keep an expired
        // profile signed out until saveSession completes, even across restarts.
        val confirmed = confirmedLogin ?: securePrefsOrNull()?.getBoolean(KEY_IS_LOGGED_IN, false)
        if (confirmed != true) return false
        val hasAccount = !getSubdomain().isNullOrBlank() && !getPupilId().isNullOrBlank()
        if (!hasAccount) return false
        if (isDemoMode()) return true
        // A session without a cookie cannot be used against schools.by; force re-login
        // rather than making the UI pretend the user is signed in.
        return !getSessionCookie().isNullOrBlank()
    }

    override fun expireSession() {
        confirmedLogin = false
        inMemorySessionCookie = null
        inMemoryCsrfToken = null
        inMemoryPersistedCookies = null
        prefs.edit {
            putBoolean(KEY_IS_LOGGED_IN, false)
            remove(KEY_SESSION_COOKIE)
            remove(KEY_CSRF_TOKEN)
            remove(KEY_PERSISTED_COOKIES)
        }
    }

    override fun clearCompletedHomework() {
        synchronized(setMutationLock) {
            prefs.edit { remove(KEY_COMPLETED_HOMEWORK) }
            if (completedHomeworkKeysFlowLazy.isInitialized()) {
                _completedHomeworkKeysFlow.value = emptySet()
            }
        }
    }

    override fun clearSession() {
        confirmedLogin = false
        temporaryDemoMode = false
        temporaryLastSync = 0L
        temporaryVerificationPause = 0L
        inMemorySubdomain = null
        inMemoryPupilId = null
        inMemoryPupilName = null
        inMemorySchoolName = null
        inMemoryClassName = null
        inMemorySessionCookie = null
        inMemoryCsrfToken = null
        inMemoryPersistedCookies = null
        synchronized(setMutationLock) {
            // Remove from the fallback file too: older app versions may have written
            // plaintext copies there, and logout must always scrub them.
            prefs.edit {
                remove(KEY_SUBDOMAIN)
                remove(KEY_PUPIL_ID)
                remove(KEY_PUPIL_NAME)
                remove(KEY_SCHOOL_NAME)
                remove(KEY_CLASS_NAME)
                remove(KEY_SESSION_COOKIE)
                remove(KEY_CSRF_TOKEN)
                remove(KEY_PERSISTED_COOKIES)
                remove(KEY_COMPLETED_HOMEWORK)
                remove(KEY_UNSEEN_NEW_MARKS)
                remove(KEY_LAST_SYNC)
                remove(KEY_VERIFICATION_PAUSE_UNTIL)
                remove(KEY_DEMO_MODE)
                putBoolean(KEY_IS_LOGGED_IN, false)
            }
            if (completedHomeworkKeysFlowLazy.isInitialized()) {
                _completedHomeworkKeysFlow.value = emptySet()
            }
            if (unseenNewMarkKeysFlowLazy.isInitialized()) {
                _unseenNewMarkKeysFlow.value = emptySet()
            }
        }
    }

    override fun setAutoSyncEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_SYNC, enabled) }
    }

    override fun isAutoSyncEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SYNC, true)

    override fun setSyncIntervalMinutes(minutes: Int) {
        prefs.edit { putInt(KEY_SYNC_INTERVAL, minutes) }
    }

    override fun getSyncIntervalMinutes(): Int = prefs.getInt(KEY_SYNC_INTERVAL, 30)

    override fun setLastSyncTimestamp(timestamp: Long) {
        securePrefsOrNull()?.edit { putLong(KEY_LAST_SYNC, timestamp) }
            ?: run { temporaryLastSync = timestamp }
    }

    override fun getLastSyncTimestamp(): Long =
        securePrefsOrNull()?.getLong(KEY_LAST_SYNC, 0L) ?: temporaryLastSync

    override fun setVerificationPauseUntil(timestamp: Long) {
        securePrefsOrNull()?.edit { putLong(KEY_VERIFICATION_PAUSE_UNTIL, timestamp) }
            ?: run { temporaryVerificationPause = timestamp }
    }

    override fun getVerificationPauseUntil(): Long =
        securePrefsOrNull()?.getLong(KEY_VERIFICATION_PAUSE_UNTIL, 0L) ?: temporaryVerificationPause

    override fun clearVerificationPause() {
        securePrefsOrNull()?.edit { remove(KEY_VERIFICATION_PAUSE_UNTIL) }
        temporaryVerificationPause = 0L
    }

    override fun setThemeMode(mode: Int) {
        prefs.edit { putInt(KEY_THEME_MODE, mode) }
    }

    override fun getThemeMode(): Int = prefs.getInt(KEY_THEME_MODE, THEME_SYSTEM)

    override fun setAccentId(accentId: String) {
        prefs.edit { putString(KEY_ACCENT_ID, accentId) }
    }

    override fun getAccentId(): String = prefs.getString(KEY_ACCENT_ID, DEFAULT_ACCENT) ?: DEFAULT_ACCENT

    override fun setMarkStyleId(styleId: String) {
        prefs.edit { putString(KEY_MARK_STYLE_ID, styleId) }
    }

    override fun getMarkStyleId(): String = prefs.getString(KEY_MARK_STYLE_ID, DEFAULT_MARK_STYLE) ?: DEFAULT_MARK_STYLE

    override fun setPowerSavingEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_POWER_SAVING, enabled) }
    }

    override fun isPowerSavingEnabled(): Boolean = prefs.getBoolean(KEY_POWER_SAVING, false)

    override fun setReduceTransparency(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_REDUCE_TRANSPARENCY, enabled) }
    }

    override fun isReduceTransparencyEnabled(): Boolean = prefs.getBoolean(KEY_REDUCE_TRANSPARENCY, false)

    override fun setIncreaseContrast(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_INCREASE_CONTRAST, enabled) }
    }

    override fun isIncreaseContrastEnabled(): Boolean = prefs.getBoolean(KEY_INCREASE_CONTRAST, false)

    override fun setGlassClarity(value: Float) {
        prefs.edit { putFloat(KEY_GLASS_CLARITY, value.coerceIn(0f, 1f)) }
    }

    override fun getGlassClarity(): Float = prefs.getFloat(KEY_GLASS_CLARITY, 0.5f)

    override fun setLanguageCode(code: String) {
        prefs.edit { putString(KEY_LANGUAGE_CODE, code) }
    }

    override fun getLanguageCode(): String = prefs.getString(KEY_LANGUAGE_CODE, DEFAULT_LANGUAGE) ?: DEFAULT_LANGUAGE

    override fun getCompletedHomeworkKeys(): Set<String> = synchronized(setMutationLock) {
        currentStringSet(KEY_COMPLETED_HOMEWORK, completedHomeworkKeysFlowLazy)
    }

    override fun setHomeworkCompleted(lessonKey: String, completed: Boolean) {
        synchronized(setMutationLock) {
            val current = currentStringSet(KEY_COMPLETED_HOMEWORK, completedHomeworkKeysFlowLazy).toMutableSet()
            if (completed) {
                current.add(lessonKey)
            } else {
                current.remove(lessonKey)
            }
            val frozen = current.toSet()
            securePrefsOrNull()?.edit { putStringSet(KEY_COMPLETED_HOMEWORK, frozen) }
            _completedHomeworkKeysFlow.value = frozen
        }
    }

    override fun getUnseenNewMarkKeys(): Set<String> = synchronized(setMutationLock) {
        currentStringSet(KEY_UNSEEN_NEW_MARKS, unseenNewMarkKeysFlowLazy)
    }

    override fun addUnseenNewMarkKeys(keys: Collection<String>) {
        if (keys.isEmpty()) return
        synchronized(setMutationLock) {
            val current = currentStringSet(KEY_UNSEEN_NEW_MARKS, unseenNewMarkKeysFlowLazy).toMutableSet()
            if (current.addAll(keys)) {
                val frozen = current.toSet()
                securePrefsOrNull()?.edit { putStringSet(KEY_UNSEEN_NEW_MARKS, frozen) }
                _unseenNewMarkKeysFlow.value = frozen
            }
        }
    }

    override fun clearUnseenNewMarkKeys() {
        synchronized(setMutationLock) {
            securePrefsOrNull()?.edit { remove(KEY_UNSEEN_NEW_MARKS) }
            _unseenNewMarkKeysFlow.value = emptySet()
        }
    }

    override fun removeUnseenNewMarkKey(key: String) {
        synchronized(setMutationLock) {
            val current = currentStringSet(KEY_UNSEEN_NEW_MARKS, unseenNewMarkKeysFlowLazy).toMutableSet()
            if (current.remove(key)) {
                val frozen = current.toSet()
                securePrefsOrNull()?.edit { putStringSet(KEY_UNSEEN_NEW_MARKS, frozen) }
                _unseenNewMarkKeysFlow.value = frozen
            }
        }
    }

    override fun hasAskedNotificationPermission(): Boolean =
        prefs.getBoolean(KEY_NOTIF_PERMISSION_ASKED, false)

    override fun setNotificationPermissionAsked() {
        prefs.edit { putBoolean(KEY_NOTIF_PERMISSION_ASKED, true) }
    }

    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        const val DEFAULT_ACCENT = "PANTONE_CLASSIC_BLUE"
        const val DEFAULT_MARK_STYLE = "GLASS_SQUIRCLE"
        const val DEFAULT_LANGUAGE = LANGUAGE_SYSTEM

        private const val TAG = "SessionStorage"
        private const val PREFS_FILE_NAME = "schools_by_encrypted_session"
        private const val KEY_SUBDOMAIN = "subdomain"
        private const val KEY_PUPIL_ID = "pupil_id"
        private const val KEY_PUPIL_NAME = "pupil_name"
        private const val KEY_SCHOOL_NAME = "school_name"
        private const val KEY_CLASS_NAME = "class_name"
        private const val KEY_SESSION_COOKIE = "session_cookie"
        private const val KEY_CSRF_TOKEN = "csrf_token"
        private const val KEY_PERSISTED_COOKIES = "persisted_cookies"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_DEMO_MODE = "is_demo_mode"
        private const val KEY_AUTO_SYNC = "auto_sync"
        private const val KEY_SYNC_INTERVAL = "sync_interval"
        private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_VERIFICATION_PAUSE_UNTIL = "verification_pause_until"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ACCENT_ID = "accent_id"
        private const val KEY_MARK_STYLE_ID = "mark_style_id"
        private const val KEY_POWER_SAVING = "power_saving"
        private const val KEY_REDUCE_TRANSPARENCY = "reduce_transparency"
        private const val KEY_INCREASE_CONTRAST = "increase_contrast"
        private const val KEY_GLASS_CLARITY = "glass_clarity"
        private const val KEY_LANGUAGE_CODE = "language_code"
        private const val KEY_COMPLETED_HOMEWORK = "completed_homework_keys"
        private const val KEY_UNSEEN_NEW_MARKS = "unseen_new_mark_keys"
        private const val KEY_NOTIF_PERMISSION_ASKED = "notif_permission_asked"
    }
}
