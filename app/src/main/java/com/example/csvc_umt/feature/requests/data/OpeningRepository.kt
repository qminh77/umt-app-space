package com.example.csvc_umt.feature.requests.data

import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.account.data.AccountRepository
import com.example.csvc_umt.feature.rooms.campusZone
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

@Serializable internal data class OpeningPolicy(val roomOpenWindowMinutes: Int)
@Serializable internal data class WorkflowStatus(val status: String)
@Serializable internal data class LoanSummary(val pending: Int, val awaitingHandover: Int)
@Serializable internal data class OpeningLoan(val status: String, val items: List<HandoverItem>)
@Serializable
internal data class HandoverItem(
    val id: String,
    val status: String,
    val title: String,
    val code: String,
    val quantity: Int,
    val roomName: String? = null,
)

@Serializable
internal data class OpenRoomBody(
    val action: String,
    val version: Int,
    val note: String? = null,
    val handedOverLoanLineIds: List<String>,
)

internal fun PermissionPolicy.canOpenRooms() = hasAll("booking.view", "booking.openRoom")

internal data class Opening(val booking: Booking, val from: Instant, val until: Instant) {
    fun active(now: Instant) = now >= from && now <= until
}

internal data class OpeningQueue(val slots: List<Opening>, val nextStart: Instant?)

internal data class Handover(val opening: Opening, val items: List<HandoverItem>)

private fun Booking.unopened() =
    status == "APPROVED" && version > 0 && roomOpenedAt == null && roomClosedAt == null &&
        assetLoanSummary?.pending == 0

internal fun Booking.opening(fallback: OpeningPolicy?): Opening? {
    if (!unopened() || workflowState != "APPROVED") return null
    val minutes = (operationPolicy ?: fallback)?.roomOpenWindowMinutes ?: return null
    if (minutes < 0) return null
    return try {
        val start = Instant.parse(startAt)
        val end = Instant.parse(endAt)
        if (end <= start) null else Opening(this, start.minusSeconds(minutes * 60L), end)
    } catch (_: java.time.DateTimeException) {
        null
    }
}

private fun Opening.withScope(detail: Booking): Opening? {
    if (booking.id != detail.id || booking.version != detail.version ||
        booking.resourceId != detail.resourceId || booking.startAt != detail.startAt ||
        booking.endAt != detail.endAt || !detail.unopened() || "OPEN_ROOM" !in detail.allowedActions ||
        (detail.workflow?.status ?: detail.workflowState ?: booking.workflowState) != "APPROVED"
    ) return null
    // Detail authorizes the primary room only. Do not infer grants on additional rooms.
    if ((booking.resourceIds + detail.resourceIds).any { it != detail.resourceId }) return null
    return copy(booking = detail.copy(workflowState = booking.workflowState, operationPolicy = booking.operationPolicy))
}

internal class OpeningRepository(
    private val api: BookingApi,
    private val account: AccountRepository,
    private val now: () -> Instant = { Instant.now() },
) {
    suspend fun available(session: Session, permissions: PermissionPolicy): ApiResult<OpeningQueue> {
        if (!permissions.canOpenRooms()) return ApiResult.Failure(ApiError.FORBIDDEN)
        val rows = account.authorized(session, true) {
            val today = now().atZone(campusZone).toLocalDate()
            val bookings = mutableListOf<Booking>()
            // An early opening window can start on the preceding calendar day.
            for (date in listOf(today, today.plusDays(1))) {
                var page = 1
                do {
                    val query = PageQuery(page, 100).parameters() + mapOf(
                        "date" to date.toString(),
                        "timezoneOffsetMinutes" to (-date.atStartOfDay(campusZone).offset.totalSeconds / 60).toString(),
                        "operationPending" to "true",
                        "status" to "APPROVED",
                    )
                    val result = api.list(session, query)
                    bookings += result.items.filter { it.unopened() && it.workflowState == "APPROVED" }
                    if (result.items.isEmpty() || result.page != page || page >= result.totalPages) break
                    page++
                } while (page <= 100_000)
            }
            bookings.distinctBy { it.id }
        }
        if (rows is ApiResult.Failure) return rows
        val candidates = (rows as ApiResult.Success).value
        val fallback = if (candidates.any { it.operationPolicy == null })
            account.authorized(session, true) { api.openingPolicy(session) } else null
        val windows = candidates.mapNotNull { it.opening((fallback as? ApiResult.Success)?.value) }
        val at = now()
        val nextStart = windows.filter { it.from > at }.minOfOrNull { it.from }
        val due = windows.filter { it.active(at) }.sortedBy { it.until }
        // Only request per-booking allowances for due rows. Bound concurrent detail reads.
        val scoped = due.chunked(4).flatMap { batch ->
            coroutineScope {
                batch.map { slot ->
                    async {
                        val detail = account.authorized(session, true) { api.detail(session, slot.booking.id) }
                        (detail as? ApiResult.Success)?.value?.let(slot::withScope)
                    }
                }.awaitAll().filterNotNull()
            }
        }
        return ApiResult.Success(OpeningQueue(scoped.filter { it.active(now()) }, nextStart))
    }

    suspend fun prepare(session: Session, slot: Opening, permissions: PermissionPolicy): ApiResult<Handover> {
        if (!permissions.canOpenRooms() || !slot.active(now()) || slot.withScope(slot.booking) == null)
            return ApiResult.Failure(ApiError.FORBIDDEN)
        val detail = account.authorized(session, true) { api.detail(session, slot.booking.id) }
        if (detail is ApiResult.Failure) return detail
        val checked = slot.withScope((detail as ApiResult.Success).value)
            ?: return ApiResult.Failure(ApiError.CONFLICT)
        val response = account.authorized(session, true) { api.loans(session, checked.booking.id) }
        if (response is ApiResult.Failure) return response
        val loans = (response as ApiResult.Success).value
        val items = loans.filter { it.status == "APPROVED" }.flatMap { it.items }
        if (loans.any { it.status == "REQUESTED" } || items.any { it.status != "RESERVED" } ||
            items.distinctBy { it.id }.size != items.size ||
            checked.booking.assetLoanSummary?.awaitingHandover != items.size || !checked.active(now())
        ) return ApiResult.Failure(ApiError.CONFLICT)
        return ApiResult.Success(Handover(checked, items))
    }

    suspend fun confirm(
        session: Session, review: Handover, selected: Set<String>, note: String,
    ): ApiResult<Unit> {
        if (note.length > 500 || selected != review.items.map { it.id }.toSet())
            return ApiResult.Failure(ApiError.INVALID_REQUEST)
        val grants = account.load(session)
        if (grants is ApiResult.Failure) return grants
        val current = prepare(session, review.opening, (grants as ApiResult.Success).value)
        if (current is ApiResult.Failure) return current
        if ((current as ApiResult.Success).value != review || !review.opening.active(now()))
            return ApiResult.Failure(ApiError.CONFLICT)
        val booking = review.opening.booking
        return account.authorized(session, false) {
            api.openRoom(session, booking.id, OpenRoomBody(
                "OPEN_ROOM", booking.version, note.trim().ifBlank { null }, selected.toList(),
            ))
        }
    }
}
