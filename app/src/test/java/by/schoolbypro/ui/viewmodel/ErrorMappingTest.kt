package by.schoolbypro.ui.viewmodel

import by.schoolbypro.data.model.AppError
import by.schoolbypro.data.network.AuthenticationException
import by.schoolbypro.data.network.CaptchaRequiredException
import by.schoolbypro.data.network.NotAuthenticatedException
import by.schoolbypro.data.network.SessionExpiredException
import by.schoolbypro.data.network.TlsCertificateException
import by.schoolbypro.data.repository.EmptyNewsResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class ErrorMappingTest {

    @Test
    fun `typed network failures map to specific user-facing errors`() {
        assertEquals(AppError.SESSION_EXPIRED, SessionExpiredException().toAppError())
        assertEquals(AppError.CAPTCHA_REQUIRED, CaptchaRequiredException("https://example.test/captcha").toAppError())
        assertEquals(AppError.LOGIN_FAILED, AuthenticationException("bad credentials").toAppError())
        assertEquals(AppError.NOT_AUTHENTICATED, NotAuthenticatedException("no session").toAppError())
        assertEquals(AppError.TLS_CERTIFICATE, TlsCertificateException("bad chain").toAppError())
        assertEquals(AppError.CACHED_NEWS, EmptyNewsResponseException().toAppError())
        assertEquals(AppError.INVALID_INPUT, SecurityException("bad subdomain").toAppError())
        assertEquals(AppError.INVALID_INPUT, IllegalArgumentException("bad quarter").toAppError())
    }

    @Test
    fun `plain IO and unknown failures map to network and generic errors`() {
        assertEquals(AppError.NETWORK, IOException("timeout").toAppError())
        assertEquals(AppError.NETWORK, RuntimeException(IOException("wrapped")).toAppError())
        assertEquals(AppError.UNKNOWN, IllegalStateException("boom").toAppError())
    }

    @Test
    fun `unexpected repository exception becomes a mapped result failure`() = runTest {
        val failure = IllegalStateException("database failure")

        val result = captureResult<Int> { throw failure }

        assertSame(failure, result.exceptionOrNull())
        assertEquals(AppError.UNKNOWN, result.exceptionOrNull()?.toAppError())
    }

    @Test
    fun `repository cancellation is not converted into a result failure`() = runTest {
        val cancellation = CancellationException("cancelled")

        try {
            captureResult<Int> { throw cancellation }
            fail("Cancellation must propagate")
        } catch (actual: CancellationException) {
            assertSame(cancellation, actual)
        }
    }
}
