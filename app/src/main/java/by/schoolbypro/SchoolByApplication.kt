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

class SchoolByApplication : Application() {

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
        instance = this

        sessionStorage = EncryptedSessionStorage(this)
        database = AppDatabase.getInstance(this)

        cookieJar = PersistentCookieJar(sessionStorage)
        val remoteDataSource = SchoolsByRemoteDataSourceImpl(cookieJar)
        repository = SchoolsByRepositoryImpl(remoteDataSource, database, sessionStorage, cookieJar)

        NotificationHelper.createNotificationChannel(this)

        if (sessionStorage.isLoggedIn() && sessionStorage.isAutoSyncEnabled()) {
            DiarySyncWorker.schedulePeriodicSync(
                this,
                sessionStorage.getSyncIntervalMinutes().toLong()
            )
        }
    }

    companion object {
        lateinit var instance: SchoolByApplication
            private set
    }
}
