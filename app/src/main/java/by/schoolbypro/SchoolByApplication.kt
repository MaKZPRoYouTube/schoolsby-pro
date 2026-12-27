package by.schoolbypro

import android.app.Application
import by.schoolbypro.data.db.AppDatabase
import by.schoolbypro.data.network.PersistentCookieJar
import by.schoolbypro.data.network.SchoolsByRemoteDataSourceImpl
import by.schoolbypro.data.repository.SchoolsByRepository
import by.schoolbypro.data.repository.SchoolsByRepositoryImpl
import by.schoolbypro.data.security.EncryptedSessionStorage
import by.schoolbypro.data.security.SessionStorage
import by.schoolbypro.worker.DiarySyncWorker
import by.schoolbypro.worker.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SchoolByApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val sessionStorage: SessionStorage by lazy { EncryptedSessionStorage(this) }
    val cookieJar by lazy { PersistentCookieJar(sessionStorage) }
    val repository: SchoolsByRepository by lazy {
        // Without the encrypted profile we cannot establish who owns the disk
        // cache. Keep this process's diary separate, including demo and logout.
        val database = AppDatabase.create(this, inMemory = sessionStorage.hasSecureStorageError())
        val remote = SchoolsByRemoteDataSourceImpl(cookieJar, cacheDir)
        SchoolsByRepositoryImpl(remote, database, sessionStorage, cookieJar)
    }

    override fun onCreate() {
        super.onCreate()

        // Warm up encrypted preferences on IO during cold start.
        appScope.launch {
            NotificationHelper.createNotificationChannel(this@SchoolByApplication)
            if (sessionStorage.isLoggedIn() && sessionStorage.isAutoSyncEnabled()) {
                DiarySyncWorker.schedulePeriodicSync(
                    this@SchoolByApplication,
                    sessionStorage.getSyncIntervalMinutes().toLong()
                )
            }
        }
    }
}
