package by.schoolbypro.ui.viewmodel

import by.schoolbypro.data.model.AppError
import by.schoolbypro.data.network.AuthenticationException
import by.schoolbypro.data.network.CaptchaRequiredException
import by.schoolbypro.data.network.NotAuthenticatedException
import by.schoolbypro.data.network.SessionExpiredException
import by.schoolbypro.data.network.TlsCertificateException
import java.io.IOException

/** Maps a data-layer failure to a localized UI category. */
internal fun Throwable?.toAppError(): AppError = when (this) {
    is CaptchaRequiredException -> AppError.CAPTCHA_REQUIRED
    is SessionExpiredException -> AppError.SESSION_EXPIRED
    is AuthenticationException -> AppError.LOGIN_FAILED
    is NotAuthenticatedException -> AppError.NOT_AUTHENTICATED
    is TlsCertificateException -> AppError.TLS_CERTIFICATE
    is SecurityException,
    is IllegalArgumentException -> AppError.INVALID_INPUT
    is IOException -> AppError.NETWORK
    else -> AppError.UNKNOWN
}
