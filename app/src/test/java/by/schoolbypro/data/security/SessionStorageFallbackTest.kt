package by.schoolbypro.data.security

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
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
