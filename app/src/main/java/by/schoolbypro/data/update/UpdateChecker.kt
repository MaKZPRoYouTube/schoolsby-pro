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
            val remoteVersion = remoteTag.trim().removePrefix("v").removePrefix("V")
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

    // Order within one version: alpha < beta < rc < stable. Ignore unknown tags.
    private val tag = Regex("""[vV]?(\d+)\.(\d+)\.(\d+)(?:-(alpha|beta|rc)(\d+))?""")

    internal fun isNewer(remote: String, local: String): Boolean {
        val candidate = parse(remote.trim()) ?: return false
        val installed = parse(local.trim().removeSuffix("-debug")) ?: return false
        for (i in candidate.indices) {
            if (candidate[i] != installed[i]) return candidate[i] > installed[i]
        }
        return false
    }

    private fun parse(version: String): List<Int>? {
        val (major, minor, patch, phase, number) = tag.matchEntire(version)?.destructured ?: return null
        val rank = listOf("alpha", "beta", "rc", "").indexOf(phase)
        val core = listOf(major, minor, patch).map { it.toIntOrNull() ?: return null }
        val sequence = number.ifEmpty { "0" }.toIntOrNull() ?: return null
        return core + rank + sequence
    }
}
