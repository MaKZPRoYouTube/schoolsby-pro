package by.schoolbypro.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptchaLogicTest {

    @Test
    fun `pupil page without challenge markers counts as solved`() {
        assertTrue(
            isCaptchaSolvedPage(
                verifiedUrl = "https://gymn.schools.by/pupil/123/dnevnik",
                hasChallengeMarkers = false,
                hasAuthMarkers = false
            )
        )
    }

    @Test
    fun `pupil page with challenge markers does not count as solved`() {
        assertFalse(
            isCaptchaSolvedPage(
                verifiedUrl = "https://gymn.schools.by/pupil/123/dnevnik",
                hasChallengeMarkers = true,
                hasAuthMarkers = true
            )
        )
    }

    @Test
    fun `captcha page never counts as solved`() {
        assertFalse(
            isCaptchaSolvedPage(
                verifiedUrl = "https://schools.by/captcha/?next=/pupil/123",
                hasChallengeMarkers = false,
                hasAuthMarkers = true
            )
        )
    }

    @Test
    fun `login page never counts as solved even with auth markers`() {
        assertFalse(
            isCaptchaSolvedPage(
                verifiedUrl = "https://schools.by/login",
                hasChallengeMarkers = false,
                hasAuthMarkers = true
            )
        )
    }

    @Test
    fun `home page needs positive auth markers and no challenge`() {
        assertTrue(
            isCaptchaSolvedPage(
                verifiedUrl = "https://schools.by/",
                hasChallengeMarkers = false,
                hasAuthMarkers = true
            )
        )
        assertFalse(
            isCaptchaSolvedPage(
                verifiedUrl = "https://schools.by/",
                hasChallengeMarkers = false,
                hasAuthMarkers = false
            )
        )
        assertFalse(
            isCaptchaSolvedPage(
                verifiedUrl = "https://schools.by/",
                hasChallengeMarkers = true,
                hasAuthMarkers = true
            )
        )
    }

    @Test
    fun `null url never counts as solved`() {
        assertFalse(
            isCaptchaSolvedPage(
                verifiedUrl = null,
                hasChallengeMarkers = false,
                hasAuthMarkers = true
            )
        )
    }
}
