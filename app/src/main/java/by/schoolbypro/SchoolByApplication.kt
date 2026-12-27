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

    lateinit var sessionStorage: SessionStorage
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var repository: SchoolsByRepository
        private set
    lateinit var cookieJar: PersistentCookieJar
        private set

    override fun onCreate() {
        super.onCreate()

        sessionStorage = EncryptedSessionStorage(this)
        database = AppDatabase.getInstance(this)

        cookieJar = PersistentCookieJar(sessionStorage)
        val remoteDataSource = SchoolsByRemoteDataSourceImpl(cookieJar, cacheDir)
        repository = SchoolsByRepositoryImpl(remoteDataSource, database, sessionStorage, cookieJar)

        // Reading encrypted preferences touches the Keystore and disk; keep it off
        // the main thread during cold start.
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
