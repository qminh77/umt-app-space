package com.example.csvc_umt.feature.requests.data

import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.account.data.AccountRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_PDF_BYTES = 16L * 1024 * 1024

internal enum class BookingPeriod {
    ALL,
    UPCOMING,
    PAST,
}

internal class BookingRepository(
    private val api: BookingApi,
    private val account: AccountRepository,
) {
    suspend fun list(
        session: Session,
        userId: String,
        queue: Boolean,
        search: String,
        page: Int,
        status: String? = null,
        day: java.time.LocalDate? = null,
        attention: Boolean = false,
        period: BookingPeriod = BookingPeriod.ALL,
        handled: Boolean = false,
    ) =
        account.authorized(session, true) {
            val query = PageQuery(page).parameters().toMutableMap()
            if (!queue && !handled) query["requesterId"] = userId
            else if (handled) query["status"] = "APPROVED"
            else if (attention) query["attention"] = "true" else query["status"] = "SUBMITTED"
            if (search.isNotBlank()) query["search"] = search.trim()
            status?.let { query["status"] = it }
            day?.let {
                val zone = com.example.csvc_umt.feature.rooms.campusZone
                query["from"] = it.atStartOfDay(zone).toInstant().toString()
                query["to"] = it.plusDays(1).atStartOfDay(zone).toInstant().toString()
            }
            if (day == null && !queue && !handled) {
                when (period) {
                    BookingPeriod.UPCOMING -> query["from"] = java.time.Instant.now().toString()
                    BookingPeriod.PAST -> query["to"] = java.time.Instant.now().toString()
                    BookingPeriod.ALL -> Unit
                }
            }
            api.list(session, query)
        }

    suspend fun detail(session: Session, id: String) =
        account.authorized(session, true) { api.detail(session, id) }

    suspend fun timeline(session: Session, id: String) =
        account.authorized(session, true) { api.timeline(session, id).items }

    suspend fun minutes(session: Session, booking: Booking): ApiResult<BookingMinutes?> {
        if (booking.status !in setOf("APPROVED", "COMPLETED")) {
            return ApiResult.Failure(ApiError.FORBIDDEN)
        }
        return account.authorized(session, true) {
            var page = 1
            var current: BookingMinutes?
            do {
                val result = api.minutes(session, booking.id, page)
                current = result.items.firstOrNull { it.belongsTo(booking) }
                if (current != null || result.items.isEmpty() || page >= result.totalPages) break
                page++
            } while (true)
            current
        }
    }

    suspend fun minutesFile(
        session: Session,
        booking: Booking,
        minutes: BookingMinutes,
    ): ApiResult<ByteArray> {
        if (!minutes.belongsTo(booking) || !minutes.readable) {
            return ApiResult.Failure(ApiError.FORBIDDEN)
        }
        val result = account.authorized(session, true) {
            withContext(Dispatchers.IO) {
                api.minutesFile(session, minutes.id).use { body ->
                    val source = body.source()
                    if (body.contentType()?.subtype != "pdf" ||
                        body.contentLength() > MAX_PDF_BYTES ||
                        !source.request(5) || source.peek().readUtf8(5) != "%PDF-" ||
                        source.request(MAX_PDF_BYTES + 1)
                    ) null else source.readByteArray()
                }
            }
        }
        return when (result) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> result.value?.let { ApiResult.Success(it) }
                ?: ApiResult.Failure(ApiError.INVALID_RESPONSE)
        }
    }

    suspend fun tasks(session: Session, id: String) =
        account.authorized(session, true) { api.tasks(session, id) }

    suspend fun cancel(session: Session, booking: Booking, reason: String) =
        account.authorized(session, false) {
            api.cancel(session, booking.id, Cancellation(booking.version, reason.trim()))
        }

    suspend fun decide(
        session: Session,
        booking: Booking,
        action: String,
        comment: String,
    ): ApiResult<Unit> {
        val tasks = tasks(session, booking.id)
        if (tasks is ApiResult.Failure) return tasks
        val available = (tasks as ApiResult.Success).value
        if (available.isEmpty()) return ApiResult.Failure(ApiError.FORBIDDEN)
        if ((action != "APPROVE" || available.any { it.override }) && comment.trim().length < 2)
            return ApiResult.Failure(ApiError.INVALID_REQUEST)
        return account.authorized(session, false) {
            api.decide(
                session,
                booking.id,
                Decision(booking.version, action, comment.trim().ifEmpty { null }),
            )
        }
    }
}
