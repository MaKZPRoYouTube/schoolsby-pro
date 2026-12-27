package by.schoolbypro.data.model

import androidx.annotation.StringRes
import by.schoolbypro.R

/**
 * User-facing failure categories. The data layer never produces localized text;
 * the UI resolves [messageRes] with the current in-app locale.
 */
enum class AppError(@param:StringRes @get:StringRes val messageRes: Int) {
    NETWORK(R.string.error_network),
    CACHED_NEWS(R.string.error_cached_news),
    LOGIN_FAILED(R.string.error_login_failed),
    PROFILE_NOT_FOUND(R.string.error_profile_not_found),
    DEMO_FAILED(R.string.error_demo_failed),
    NOT_AUTHENTICATED(R.string.error_not_authenticated),
    INVALID_INPUT(R.string.error_invalid_input),
    CAPTCHA_REQUIRED(R.string.error_captcha_required),
    SESSION_EXPIRED(R.string.error_session_expired),
    TLS_CERTIFICATE(R.string.error_tls_certificate),
    UNKNOWN(R.string.error_unknown)
}
