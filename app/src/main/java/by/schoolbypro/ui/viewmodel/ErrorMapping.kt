package by.schoolbypro.ui.viewmodel

import by.schoolbypro.data.model.AppError
import by.schoolbypro.data.network.AuthenticationException
import by.schoolbypro.data.network.CaptchaRequiredException
import by.schoolbypro.data.network.NotAuthenticatedException
import by.schoolbypro.data.network.SessionExpiredException
import by.schoolbypro.data.network.TlsCertificateException
import by.schoolbypro.data.repository.EmptyNewsResponseException
import kotlinx.coroutines.CancellationException
import java.io.IOException

/**
 * Keeps unexpected repository exceptions on the same error path as explicit failures.
 * Cancellation remains control flow and must not be converted into a user-facing error.
 */
internal suspend fun <T> captureResult(block: suspend () -> Result<T>): Result<T> =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

/**
 * Maps a data-layer failure (including wrapped causes) to a localized UI category.
 *
 * Callers must only invoke this for an actual failure, e.g. `ex?.toAppError()?.messageRes`,
 * so a successful result keeps the error banner empty.
 */
internal fun Throwable.toAppError(): AppError {
    var current: Throwable? = this
    val seen = HashSet<Throwable>()
    while (current != null && seen.add(current)) {
        when (current) {
            is CaptchaRequiredException -> return AppError.CAPTCHA_REQUIRED
            is SessionExpiredException -> return AppError.SESSION_EXPIRED
            is AuthenticationException -> return AppError.LOGIN_FAILED
            is NotAuthenticatedException -> return AppError.NOT_AUTHENTICATED
            is TlsCertificateException -> return AppError.TLS_CERTIFICATE
            is EmptyNewsResponseException -> return AppError.CACHED_NEWS
            is SecurityException,
            is IllegalArgumentException -> return AppError.INVALID_INPUT
            is IOException -> return AppError.NETWORK
        }
        current = current.cause
    }
    return AppError.UNKNOWN
}
