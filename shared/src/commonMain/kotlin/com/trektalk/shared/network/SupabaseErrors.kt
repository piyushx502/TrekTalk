package com.trektalk.shared.network

import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.io.IOException

private const val CHECK_VIOLATION = "23514"

/** The only place that knows how the server words its refusals. The texts are in the files under supabase/. */
internal fun Exception.toAppError(): AppError = when (this) {
    is AppError -> this
    is RestException -> refusal(this)
    is HttpRequestException, is IOException -> AppError.Offline(this)
    else -> AppError.Unknown(cause = this)
}

private fun refusal(e: RestException): AppError = when {
    "invalid squad or secret" in e.error -> AppError.NotFound()
    "not a member" in e.error -> AppError.Forbidden.NotAMember()
    "not allowed" in e.error -> AppError.Forbidden.NotAllowed()
    "squad full" in e.error -> AppError.Conflict.SquadFull()
    "too many waiting" in e.error -> AppError.RateLimited.TooManyWaiting()
    "already answered" in e.error -> AppError.Conflict.AlreadyAnswered()
    "squad changed" in e.error -> AppError.Conflict.SquadChanged()
    "too many squads" in e.error -> AppError.RateLimited.TooManyRequests()
    "too many messages" in e.error -> AppError.RateLimited.TooManyMessages()
    (e as? PostgrestRestException)?.code == CHECK_VIOLATION -> AppError.Validation()
    e.statusCode == 401 -> AppError.Unauthorized(e)
    e.statusCode == 429 -> AppError.RateLimited.TooManyRequests()
    e.statusCode >= 500 -> AppError.Server(e.statusCode, e)
    else -> AppError.Unknown(cause = e)
}
