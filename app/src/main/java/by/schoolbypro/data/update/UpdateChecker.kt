package by.schoolbypro.data.update

import android.content.Context
import by.schoolbypro.util.getPackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Anonymous once-a-day check for a newer GitHub release.
 *
 * On launch the app asks the GitHub Releases API for the latest tag and, when it
 * is newer than the installed version (and the user has not dismissed exactly
 * that version), surfaces [UpdateInfo] so the UI can offer the release page.
 * Every failure (offline, rate limit, malformed payload) is silent: the check
 * must never block or break startup. Only non-sensitive bookkeeping (last-check
 * time, dismissed version name) is stored, in a plain preferences file.
 */
object UpdateChecker {

    data class UpdateInfo(
        val versionName: String,
        val releaseUrl: String
    )

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/MaKZPRoYouTube/schoolsby-pro/releases/latest"
    private const val RELEASES_PAGE =
        "https://github.com/MaKZPRoYouTube/schoolsby-pro/releases/latest"

    private const val PREFS_NAME = "update_check"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_DISMISSED_VERSION = "dismissed_version"
    private const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    suspend fun check(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (now - prefs.getLong(KEY_LAST_CHECK_MS, 0L) < CHECK_INTERVAL_MS) {
                return@withContext null
            }
            // Record the attempt up front so offline launches do not hammer the API.
            prefs.edit().putLong(KEY_LAST_CHECK_MS, now).apply()

            val localVersion = localVersionName(context) ?: return@withContext null
            val remoteTag = fetchLatestTag() ?: return@withContext null
            val remoteVersion = remoteTag.removePrefix("v")
            if (!isNewer(remoteVersion, localVersion)) return@withContext null
            if (prefs.getString(KEY_DISMISSED_VERSION, null) == remoteVersion) return@withContext null

            UpdateInfo(versionName = remoteVersion, releaseUrl = RELEASES_PAGE)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun dismiss(context: Context, versionName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DISMISSED_VERSION, versionName)
            .apply()
    }

    private fun localVersionName(context: Context): String? =
        context.getPackageInfoCompat()?.versionName?.takeIf { it.isNotBlank() }

    private fun fetchLatestTag(): String? {
        val request = Request.Builder()
            .url(LATEST_RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Scholar-Android")
            .get()
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body?.string() ?: return@use null
            JSONObject(body).optString("tag_name").takeIf { it.isNotBlank() }
        }
    }

    /**
     * Compares versions like `1.0.0-beta26` (leading `v` tolerated).
     * Numeric core first; a plain release outranks any beta of the same core.
     */
    internal fun isNewer(remote: String, local: String): Boolean {
        val (remoteParts, remoteBeta) = parse(remote)
        val (localParts, localBeta) = parse(local)
        val size = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until size) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return remoteBeta > localBeta
    }

    private fun parse(version: String): Pair<List<Int>, Int> {
        val clean = version.trim().removePrefix("v").removePrefix("V")
        val core = clean.substringBefore('-')
        val parts = core.split('.').mapNotNull { it.toIntOrNull() }
        val beta = Regex("""beta(\d+)""").find(clean)?.groupValues?.get(1)?.toIntOrNull()
        // No beta suffix = final release, newer than any beta of the same core.
        return parts to (beta ?: Int.MAX_VALUE)
    }
}
