package by.schoolbypro.ui.viewmodel

import by.schoolbypro.data.model.AppError
import by.schoolbypro.data.network.AuthenticationException
import by.schoolbypro.data.network.CaptchaRequiredException
import by.schoolbypro.data.network.NotAuthenticatedException
import by.schoolbypro.data.network.SessionExpiredException
import by.schoolbypro.data.network.TlsCertificateException
import org.junit.Assert.assertEquals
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
        assertEquals(AppError.INVALID_INPUT, SecurityException("bad subdomain").toAppError())
        assertEquals(AppError.INVALID_INPUT, IllegalArgumentException("bad quarter").toAppError())
    }

    @Test
    fun `plain IO and unknown failures map to network and generic errors`() {
        assertEquals(AppError.NETWORK, IOException("timeout").toAppError())
        assertEquals(AppError.NETWORK, RuntimeException(IOException("wrapped")).toAppError())
        assertEquals(AppError.UNKNOWN, IllegalStateException("boom").toAppError())
        assertEquals(AppError.UNKNOWN, null.toAppError())
    }
}
