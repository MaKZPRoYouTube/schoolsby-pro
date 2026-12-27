package by.schoolbypro.data.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `candidates sort numerically between beta and stable`() {
        val ascending = listOf("1.0.0-alpha2", "1.0.0-beta34", "1.0.0-rc1", "1.0.0-rc10", "1.0.0")
        for ((older, newer) in ascending.zipWithNext()) {
            assertTrue(UpdateChecker.isNewer("v$newer", "$older-debug"))
            assertFalse(UpdateChecker.isNewer(older, newer))
        }
    }

    @Test
    fun `malformed tags never trigger an update`() {
        for (tag in listOf("9.x.0", "9.0", "9.0.0-debug", "1.0.0-rc", "1.0.0-beta99999999999")) {
            assertFalse(tag, UpdateChecker.isNewer(tag, "1.0.0-beta34"))
        }
        assertFalse(UpdateChecker.isNewer("1.0.0", "unknown"))
    }

    @Test
    fun `newer beta with v prefix is detected`() {
        assertTrue(UpdateChecker.isNewer("v1.0.0-beta27", "1.0.0-beta26"))
        assertTrue(UpdateChecker.isNewer("1.0.0-beta26", "1.0.0-beta25"))
    }

    @Test
    fun `same or older versions are not newer`() {
        assertFalse(UpdateChecker.isNewer("1.0.0-beta26", "1.0.0-beta26"))
        assertFalse(UpdateChecker.isNewer("v1.0.0-beta25", "1.0.0-beta26"))
        assertFalse(UpdateChecker.isNewer("1.0.0-beta26", "v1.0.0-beta26"))
    }

    @Test
    fun `core version dominates beta number`() {
        assertTrue(UpdateChecker.isNewer("1.0.1-beta1", "1.0.0-beta99"))
        assertFalse(UpdateChecker.isNewer("1.0.0-beta99", "1.0.1-beta1"))
    }

    @Test
    fun `final release outranks any beta of same core`() {
        assertTrue(UpdateChecker.isNewer("1.0.0", "1.0.0-beta26"))
        assertFalse(UpdateChecker.isNewer("1.0.0-beta26", "1.0.0"))
    }

    @Test
    fun `debug suffix local version still compares sanely`() {
        // Installed debug builds report e.g. "1.0.0-beta26-debug" via versionNameSuffix.
        assertTrue(UpdateChecker.isNewer("v1.0.0-beta27", "1.0.0-beta26-debug"))
        assertFalse(UpdateChecker.isNewer("v1.0.0-beta26", "1.0.0-beta26-debug"))
    }
}
