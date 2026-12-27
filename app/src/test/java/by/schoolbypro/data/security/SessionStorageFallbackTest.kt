package by.schoolbypro.data.security

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression test for the memory-only storage mode: when encrypted storage is
 * unavailable, homework checkmarks and unseen-mark keys must accumulate in the
 * in-memory flows instead of each mutation restarting from the (always empty)
 * secure set and keeping only the last key.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionStorageFallbackTest {

    @Test
    @Config(sdk = [26, 35])
    fun `an unfinished login cannot reactivate an expired profile`() {
        val storage = EncryptedSessionStorage(ApplicationProvider.getApplicationContext())
        storage.saveSession("first", "11", "Student", "School", "fixture", null)
        assertEquals(true, storage.isLoggedIn())
        storage.expireSession()
        assertEquals(false, storage.isLoggedIn())
        // The portal can set a cookie before sign-in has confirmed the pupil.
        storage.saveCookies("pending", null)
        assertEquals(false, storage.isLoggedIn())
        assertEquals("Student", storage.getPupilName())
        storage.saveSession("second", "22", null, null, "confirmed", null)
        assertEquals(true, storage.isLoggedIn())
        assertNull(storage.getPupilName())
    }

    @Test
    fun `partial profile survives reauthentication only for the same pupil and school`() {
        val storage = EncryptedSessionStorage(ApplicationProvider.getApplicationContext())
        for ((school, pupil) in listOf("first" to "12", "second" to "11")) {
            storage.saveSession("first", "11", "Student", "School", null, null)
            storage.saveProfileDetails(null, null, "8A")
            storage.expireSession()
            storage.saveSession("FIRST", "11", null, null, null, null)
            assertEquals("Student", storage.getPupilName())
            assertEquals("School", storage.getSchoolName())
            assertEquals("8A", storage.getClassName())
            storage.expireSession()
            storage.saveSession(school, pupil, null, null, null, null)
            assertNull(storage.getPupilName())
            assertNull(storage.getSchoolName())
            assertNull(storage.getClassName())
        }
    }

    @Test
    fun `logout resets diary state but keeps appearance and sync preferences`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val storage = EncryptedSessionStorage(context)
        storage.setLanguageCode("be")
        storage.setGlassClarity(1.5f)
        storage.setAutoSyncEnabled(false)
        storage.setSyncIntervalMinutes(60)
        storage.setDemoMode(true)
        storage.setHomeworkCompleted("demo", true)
        storage.addUnseenNewMarkKeys(listOf("mark"))
        storage.setLastSyncTimestamp(1234L)
        storage.clearSession()
        assertEquals(emptySet<String>(), storage.completedHomeworkKeysFlow.value)
        assertEquals(emptySet<String>(), storage.unseenNewMarkKeysFlow.value)
        val reopened = EncryptedSessionStorage(context)
        assertEquals(false, reopened.isDemoMode())
        assertEquals(0L, reopened.getLastSyncTimestamp())
        assertEquals("be", reopened.getLanguageCode())
        assertEquals(1f, reopened.getGlassClarity(), 0f)
        assertEquals(false, reopened.isAutoSyncEnabled())
        assertEquals(60, reopened.getSyncIntervalMinutes())
    }

    @Test
    fun `memory only mode accumulates homework and new mark keys`() {
        val storage = EncryptedSessionStorage(
            ApplicationProvider.getApplicationContext<android.content.Context>()
        )
        // Skipped (not silently passed) if a keystore is available in the test
        // runtime: the bug only exists on the memory-only path.
        assumeTrue(storage.hasSecureStorageError())

        storage.setHomeworkCompleted("a", true)
        storage.setHomeworkCompleted("b", true)
        storage.addUnseenNewMarkKeys(listOf("x"))
        storage.addUnseenNewMarkKeys(listOf("y"))
        storage.removeUnseenNewMarkKey("x")

        assertEquals(setOf("a", "b"), storage.getCompletedHomeworkKeys())
        assertEquals(setOf("a", "b"), storage.completedHomeworkKeysFlow.value)
        assertEquals(setOf("y"), storage.getUnseenNewMarkKeys())
    }
}
