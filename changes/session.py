from pathlib import Path

A = "app/src/main/java/by/schoolbypro/"
T = "app/src/test/java/by/schoolbypro/data/repository/RepositorySyncTest.kt"


def sub(path, old, new):
    p = Path(path)
    s = p.read_text()
    assert s.count(old) == 1, (path, old, s.count(old))
    p.write_text(s.replace(old, new))


S = A + "data/security/SessionStorage.kt"
sub(S, "    fun clearSession()\n", """    fun clearSession()

    /** Drops only the credentials; the account and its local data stay for the next sign-in. */
    fun expireSession() = Unit

    /** Forgets homework checkmarks, used when a different pupil signs in. */
    fun clearCompletedHomework() = Unit
""")
sub(S, "    override fun clearSession() {\n", """    override fun expireSession() {
        inMemorySessionCookie = null
        inMemoryCsrfToken = null
        inMemoryPersistedCookies = null
        prefs.edit()
            .remove(KEY_SESSION_COOKIE)
            .remove(KEY_CSRF_TOKEN)
            .remove(KEY_PERSISTED_COOKIES)
            .apply()
        securePrefsOrNull()?.edit()
            ?.remove(KEY_SESSION_COOKIE)
            ?.remove(KEY_CSRF_TOKEN)
            ?.remove(KEY_PERSISTED_COOKIES)
            ?.apply()
    }

    override fun clearCompletedHomework() {
        synchronized(setMutationLock) {
            prefs.edit().remove(KEY_COMPLETED_HOMEWORK).apply()
            securePrefsOrNull()?.edit()?.remove(KEY_COMPLETED_HOMEWORK)?.apply()
            if (completedHomeworkKeysFlowLazy.isInitialized()) {
                _completedHomeworkKeysFlow.value = emptySet()
            }
        }
    }

    override fun clearSession() {
""")

R = A + "data/repository/SchoolsByRepository.kt"
sub(R, "    fun logout()\n\n    fun getQuarters()", """    fun logout()
    fun expireSession()

    fun getQuarters()""")
sub(R, """                syncMutex.withLock {
                    termMarksMutex.withLock {
                        database.clearAllTables()
                    }
                }
                sessionStorage.clearUnseenNewMarkKeys()
""", """                lastDefaultDiarySyncAt = 0L
                lastTermMarksSyncAt = 0L
                _currentWeek.value = null
                syncMutex.withLock {
                    termMarksMutex.withLock {
                        // Room forbids clearAllTables() on the main thread.
                        kotlinx.coroutines.withContext(Dispatchers.IO) {
                            database.clearAllTables()
                        }
                    }
                }
                sessionStorage.clearUnseenNewMarkKeys()
                sessionStorage.clearCompletedHomework()
""")
sub(R, "    override fun logout() {\n", """    override fun expireSession() {
        cancelActiveBackgroundWork()
        lastDefaultDiarySyncAt = 0L
        lastTermMarksSyncAt = 0L
        cookieJar.clear()
        sessionStorage.expireSession()
    }

    override fun logout() {
""")

V = A + "ui/viewmodel/ViewModels.kt"
sub(V, "    fun logout() {\n        pendingUsername = null\n", """    /** The server session ended: ask to sign in again but keep the offline data. */
    fun expireSession() {
        pendingUsername = null
        pendingPassword = null
        repository.expireSession()
        DiarySyncWorker.cancelPeriodicSync(appContext)
        _uiState.value = AuthUiState(isLoggedIn = false, isDemoMode = false)
    }

    fun logout() {
        pendingUsername = null
""")

sub(A + "ui/MainActivity.kt", """            authViewModel.logout()
            onLoggedOut()
        }
    }
""", """            authViewModel.expireSession()
            onLoggedOut()
        }
    }
""")

sub(T, "        override fun clearSession() { loggedIn = false }\n", """        override fun clearSession() {
            loggedIn = false
            pupilId = null
        }
        override fun expireSession() { loggedIn = false }
        override fun clearCompletedHomework() { _completed.value = emptySet() }
""")
sub(T, "    private fun week(\n", """    @Test
    fun expiredSessionKeepsAccountAndCachedData() = runTest {
        database.diaryDao().insertQuarters(
            listOf(QuarterEntity(id = "1", pupilId = "1000001", label = "1", isCurrent = true))
        )

        repository.expireSession()

        assertEquals("1000001", storage.getPupilId())
        assertTrue(!storage.isLoggedIn())
        assertTrue(database.diaryDao().getQuarters("1000001").first().isNotEmpty())
    }

    private fun week(
""")
