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
import by.schoolbypro.data.network.CaptchaRequiredException
import by.schoolbypro.data.network.NotAuthenticatedException
import by.schoolbypro.data.network.SessionExpiredException
import by.schoolbypro.data.repository.SchoolsByRepository
import by.schoolbypro.data.repository.SyncSession
import by.schoolbypro.data.security.EncryptedSessionStorage
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.data.security.matchesAccount
import by.schoolbypro.domain.model.NewMarkEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class DiarySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // Only the application's repository observes sign-out and account changes.
        val app = applicationContext as? SchoolByApplication ?: return Result.failure()
        return try {
            syncOnce(app.sessionStorage, app.repository, runAttemptCount) { marks ->
                NotificationHelper.showNewMarksNotification(app, marks)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            handleFailure(e, runAttemptCount)
        }
    }

    companion object {
        private const val TAG = "DiarySyncWorker"
        private const val WORK_NAME = "schools_by_periodic_diary_sync"
        private const val MAX_RETRY_ATTEMPTS = 3
        private const val VERIFICATION_PAUSE_MS = 6L * 60L * 60L * 1000L
        private const val KEY_SYNC_ERROR = "sync_error"

        internal suspend fun syncOnce(
            sessionStorage: SessionStorage,
            repository: SchoolsByRepository,
            runAttemptCount: Int,
            notify: (List<NewMarkEvent>) -> Unit
        ): Result {
            if (!canSync(sessionStorage)) return Result.success()

            // After a captcha/expired session we pause background network attempts
            // instead of hammering the portal on every periodic run. Foreground
            // syncs are unaffected and clear the pause on success.
            if (System.currentTimeMillis() < sessionStorage.getVerificationPauseUntil()) {
                return Result.success()
            }

            val owner = repository.activeSession ?: return Result.success()
            val school = sessionStorage.getSubdomain() ?: return Result.success()
            val pupil = sessionStorage.getPupilId() ?: return Result.success()
            val syncResult = try {
                repository.syncDiary(force = true, expectedSession = owner)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                kotlin.Result.failure(e)
            }
            // Sign-out clears posted marks on the UI thread. Serialize the last
            // ownership check and notification with that clear, even after a retry.
            return withContext(Dispatchers.Main.immediate) {
                if (!canDeliver(sessionStorage, repository, owner, school, pupil)) return@withContext Result.success()
                val newMarks = syncResult.getOrElse { error ->
                    if (error is CancellationException) throw error
                    if (error is NotAuthenticatedException) return@withContext Result.success()
                    if (error is CaptchaRequiredException || error is SessionExpiredException) {
                        sessionStorage.setVerificationPauseUntil(System.currentTimeMillis() + VERIFICATION_PAUSE_MS)
                    }
                    return@withContext handleFailure(error, runAttemptCount)
                }
                if (newMarks.isNotEmpty()) {
                    try {
                        notify(newMarks)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.w(TAG, "Failed to dispatch new marks notification", e)
                    }
                }
                Result.success()
            }
        }

        private fun handleFailure(error: Throwable, attempt: Int): Result {
            // Portal error messages may contain pupil URLs. Only retain the category.
            val category = error.javaClass.simpleName
            Log.w(TAG, "Diary sync failed on attempt $attempt: $category")
            val retryable = error !is SecurityException && error !is IllegalArgumentException &&
                error !is CaptchaRequiredException && error !is SessionExpiredException
            return if (retryable && attempt < MAX_RETRY_ATTEMPTS) Result.retry()
            else Result.failure(workDataOf(KEY_SYNC_ERROR to category))
        }

        internal fun canSync(storage: SessionStorage): Boolean =
            storage.isAutoSyncEnabled() && !storage.isDemoMode() && storage.isLoggedIn()

        internal fun canDeliver(
            storage: SessionStorage,
            repository: SchoolsByRepository,
            owner: SyncSession,
            school: String,
            pupil: String
        ): Boolean = repository.activeSession === owner && canSync(storage) && storage.matchesAccount(school, pupil)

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
