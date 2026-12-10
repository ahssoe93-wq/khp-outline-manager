package com.khp.outline.manager.domain

import com.khp.outline.manager.api.ApiError
import com.khp.outline.manager.api.WrongSecretException
import java.io.IOException
import javax.net.ssl.SSLException
import org.json.JSONException

/**
 * v1.0.17 (item 5): refresh failures speak their exact reason instead
 * of one generic "could not refresh" — the toast tells the user
 * whether the phone is offline, the server cannot be reached, or the
 * Management URL / secret is wrong. Pure / unit-testable; mirrors
 * [com.khp.outline.manager.api.OutlineApi.classifyError] with one
 * extra first step: when the phone has no internet at all, the cause
 * is [ApiError.NoInternet] whatever the exception says (an offline
 * phone throws IOException too, and must not be blamed on the
 * server). A null exception (unknown failure shape) is Generic.
 */
fun classifyRefreshError(online: Boolean, error: Throwable?): ApiError {
    if (!online) return ApiError.NoInternet
    return when (error) {
        is WrongSecretException -> ApiError.WrongSecret
        is SSLException -> ApiError.Certificate
        is JSONException -> ApiError.ParseError
        is IOException -> ApiError.Unreachable
        else -> ApiError.Generic
    }
}
