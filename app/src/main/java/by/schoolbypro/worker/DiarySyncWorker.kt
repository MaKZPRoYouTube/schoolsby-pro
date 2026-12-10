package by.schoolbypro.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import by.schoolbypro.data.db.AppDatabase
import by.schoolbypro.data.network.PersistentCookieJar
import by.schoolbypro.data.network.SchoolsByRemoteDataSourceImpl
import by.schoolbypro.data.repository.SchoolsByRepositoryImpl
import by.schoolbypro.data.security.EncryptedSessionStorage
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class DiarySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val sessionStorage = EncryptedSessionStorage(applicationContext)

        if (!sessionStorage.isLoggedIn() || !sessionStorage.isAutoSyncEnabled()) {
            return Result.success()
        }

        return try {
            val cookieJar = PersistentCookieJar(sessionStorage)
            val remoteDataSource = SchoolsByRemoteDataSourceImpl(cookieJar)
            val database = AppDatabase.getInstance(applicationContext)
            val repository = SchoolsByRepositoryImpl(remoteDataSource, database, sessionStorage, cookieJar)

            val syncResult = repository.syncDiary()
            if (syncResult.isSuccess) {
                val newMarks = syncResult.getOrThrow()
                if (newMarks.isNotEmpty()) {
                    NotificationHelper.showNewMarksNotification(applicationContext, newMarks)
                }
                Result.success()
            } else {
                if (runAttemptCount >= 3) Result.failure() else Result.retry()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "schools_by_periodic_diary_sync"

        fun schedulePeriodicSync(context: Context, intervalMinutes: Long = 30) {
            val storage = EncryptedSessionStorage(context)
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
