package by.schoolbypro.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import by.schoolbypro.SchoolByApplication
import by.schoolbypro.data.db.AppDatabase
import by.schoolbypro.data.network.CaptchaRequiredException
import by.schoolbypro.data.network.PersistentCookieJar
import by.schoolbypro.data.network.SchoolsByRemoteDataSourceImpl
import by.schoolbypro.data.network.SessionExpiredException
import by.schoolbypro.data.repository.SchoolsByRepositoryImpl
import by.schoolbypro.data.security.EncryptedSessionStorage
import by.schoolbypro.data.security.SessionStorage
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.util.concurrent.TimeUnit

class DiarySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private var sessionStorageOrNull: by.schoolbypro.data.security.SessionStorage? = null

    override suspend fun doWork(): Result {
        return try {
            val app = applicationContext as? SchoolByApplication
            val sessionStorage = app?.sessionStorage ?: EncryptedSessionStorage(applicationContext)
            sessionStorageOrNull = sessionStorage

            if (!canSync(sessionStorage)) {
                return Result.success()
            }

            // After a captcha/expired session we pause background network attempts
            // instead of hammering the portal on every periodic run. Foreground
            // syncs are unaffected and clear the pause on success.
            if (System.currentTimeMillis() < sessionStorage.getVerificationPauseUntil()) {
                return Result.success()
            }

            val repository = app?.repository ?: run {
                val cookieJar = PersistentCookieJar(sessionStorage)
                val remoteDataSource = SchoolsByRemoteDataSourceImpl(
                    cookieJar,
                    applicationContext.cacheDir
                )
                val database = AppDatabase.getInstance(applicationContext)
                SchoolsByRepositoryImpl(remoteDataSource, database, sessionStorage, cookieJar)
            }

            val syncResult = repository.syncDiary(force = true)
            if (syncResult.isSuccess) {
                sessionStorage.clearVerificationPause()
                val newMarks = syncResult.getOrNull().orEmpty()
                if (newMarks.isNotEmpty()) {
                    try {
                        NotificationHelper.showNewMarksNotification(applicationContext, newMarks)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.w(TAG, "Failed to dispatch new marks notification", e)
                    }
                }
                Result.success()
            } else {
                val error = syncResult.exceptionOrNull()
                if (error is CancellationException) throw error
                Log.w(TAG, "Diary sync returned failure on attempt $runAttemptCount", error)
                handleFailure(error, sessionStorage)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "Diary sync threw exception on attempt $runAttemptCount", e)
            handleFailure(e, sessionStorageOrNull)
        }
    }

    private fun handleFailure(
        error: Throwable?,
        sessionStorage: by.schoolbypro.data.security.SessionStorage?
    ): Result {
        if (error is CaptchaRequiredException || error is SessionExpiredException) {
            sessionStorage?.setVerificationPauseUntil(
                System.currentTimeMillis() + VERIFICATION_PAUSE_MS
            )
        }
        val shouldRetry = runAttemptCount < MAX_RETRY_ATTEMPTS && when (error) {
            is SecurityException,
            is IllegalArgumentException,
            is CaptchaRequiredException,
            is SessionExpiredException -> false
            is IOException -> true
            else -> true
        }
        return if (shouldRetry) {
            Result.retry()
        } else {
            Result.failure(
                workDataOf(KEY_SYNC_ERROR to (error?.message ?: "Unknown sync error"))
            )
        }
    }

    companion object {
        private const val TAG = "DiarySyncWorker"
        private const val WORK_NAME = "schools_by_periodic_diary_sync"
        private const val MAX_RETRY_ATTEMPTS = 3
        private const val VERIFICATION_PAUSE_MS = 6L * 60L * 60L * 1000L
        private const val KEY_SYNC_ERROR = "sync_error"

        internal fun canSync(storage: SessionStorage): Boolean =
            storage.isAutoSyncEnabled() && !storage.isDemoMode() && storage.isLoggedIn()

        fun schedulePeriodicSync(context: Context, intervalMinutes: Long = 30) {
            val storage = (context.applicationContext as? SchoolByApplication)?.sessionStorage
                ?: EncryptedSessionStorage(context)
            if (!canSync(storage)) {
                cancelPeriodicSync(context)
                return
            }
            val effectiveInterval = if (storage.isPowerSavingEnabled()) {
                maxOf(60L, intervalMinutes)
            } else {
                intervalMinutes.coerceAtLeast(15)
            }

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .setRequiresStorageNotLow(true)
                .build()

            val flexInterval = (effectiveInterval / 2).coerceAtLeast(5)
            val syncRequest = PeriodicWorkRequestBuilder<DiarySyncWorker>(
                effectiveInterval,
                TimeUnit.MINUTES,
                flexInterval,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    15,
                    TimeUnit.MINUTES
                )
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                syncRequest
            )
        }

        fun cancelPeriodicSync(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
