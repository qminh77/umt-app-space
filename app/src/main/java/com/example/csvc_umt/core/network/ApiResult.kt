package com.example.csvc_umt.core.network

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>

    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

enum class ApiError {
    UNAUTHORIZED,
    FORBIDDEN,
    NOT_FOUND,
    CONFLICT,
    RATE_LIMITED,
    RETRY_ACTION,
    INVALID_REQUEST,
    SERVER,
    NETWORK,
    INVALID_RESPONSE,
}

/** Do not expose response bodies, exception messages, or credentials to the UI. */
suspend fun <T> apiRequest(block: suspend () -> T): ApiResult<T> {
    return try {
        ApiResult.Success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: HttpException) {
        error.response()?.errorBody()?.close()
        ApiResult.Failure(errorForStatus(error.code()))
    } catch (_: SerializationException) {
        ApiResult.Failure(ApiError.INVALID_RESPONSE)
    } catch (_: IOException) {
        ApiResult.Failure(ApiError.NETWORK)
    }
}

internal fun errorForStatus(status: Int): ApiError =
    when (status) {
        401 -> ApiError.UNAUTHORIZED
        403 -> ApiError.FORBIDDEN
        404 -> ApiError.NOT_FOUND
        409 -> ApiError.CONFLICT
        429 -> ApiError.RATE_LIMITED
        in 400..499 -> ApiError.INVALID_REQUEST
        else -> ApiError.SERVER
    }
