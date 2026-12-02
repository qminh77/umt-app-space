package com.example.csvc_umt.feature.requests

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.requests.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal data class RequestsState(
    val queue: Boolean = false,
    val query: String = "",
    val page: Int = 1,
    val pages: Int = 1,
    val status: String? = null,
    val period: BookingPeriod = BookingPeriod.ALL,
    val items: List<Booking> = emptyList(),
    val detailId: String? = null,
    val detail: Booking? = null,
    val refreshingMinutes: Boolean = false,
    val minutes: ApiResult<BookingMinutes>? = null,
    val timeline: List<TimelineItem> = emptyList(),
    val tasks: List<DecisionTask> = emptyList(),
    val loading: Boolean = true,
    val writing: Boolean = false,
    val error: ApiError? = null,
    val selected: Map<String, Booking> = emptyMap(),
    val results: Map<String, ApiResult<Unit>> = emptyMap(),
    val handled: Boolean = false,
)

internal class RequestsViewModel(
    private val repository: BookingRepository,
    private val session: Session,
    private val userId: String,
    private val permissions: PermissionPolicy,
) : ViewModel() {
    private val mutable = MutableStateFlow(RequestsState())
    val state = mutable.asStateFlow()
    private var loading: Job? = null
    private var minutesJob: Job? = null

    init {
        list()
    }

    fun list(
        queue: Boolean = state.value.queue,
        search: String = state.value.query,
        page: Int = state.value.page,
        status: String? = state.value.status,
        period: BookingPeriod = state.value.period,
        handled: Boolean = state.value.handled,
    ) {
        if (
            state.value.writing ||
                ((queue || handled) && !permissions.hasAny("booking.approve"))
        )
            return
        minutesJob?.cancel()
        loading?.cancel()
        val previous = state.value
        mutable.value =
            RequestsState(
                queue,
                search,
                page,
                status = status,
                period = period,
                results =
                    previous.results
                        .takeIf { queue == previous.queue && handled == previous.handled }
                        .orEmpty(),
                handled = handled,
            )
        loading =
            viewModelScope.launch {
                when (
                    val result =
                        repository.list(
                            session,
                            userId,
                            queue,
                            search,
                            page,
                            status,
                            attention = permissions.hasAny("booking.center.view"),
                            period = period,
                            handled = handled,
                        )
                ) {
                    is ApiResult.Failure ->
                        mutable.update { it.copy(loading = false, error = result.error) }
                    is ApiResult.Success ->
                        mutable.update {
                            it.copy(
                                items = result.value.items,
                                pages = result.value.totalPages,
                                loading = false,
                            )
                        }
                }
            }
    }

    fun open(id: String) {
        if (state.value.writing) return
        minutesJob?.cancel()
        loading?.cancel()
        mutable.update {
            it.copy(
                detailId = id,
                detail = null,
                minutes = null,
                refreshingMinutes = false,
                timeline = emptyList(),
                tasks = emptyList(),
                loading = true,
                error = null,
                results = emptyMap(),
            )
        }
        loading =
            viewModelScope.launch {
                val result = repository.detail(session, id)
                if (result is ApiResult.Failure) {
                    mutable.update { it.copy(loading = false, error = result.error) }
                    return@launch
                }
                val booking = (result as ApiResult.Success).value
                mutable.update { it.copy(detail = booking) }
                val history = repository.timeline(session, id)
                val tasks =
                    if (booking.status == "SUBMITTED" && permissions.hasAny("booking.approve"))
                        repository.tasks(session, id)
                    else ApiResult.Success(emptyList())
                mutable.update {
                    it.copy(
                        loading = false,
                        timeline = (history as? ApiResult.Success)?.value.orEmpty().chronological(),
                        tasks = (tasks as? ApiResult.Success)?.value.orEmpty(),
                        error =
                            (history as? ApiResult.Failure)?.error
                                ?: (tasks as? ApiResult.Failure)?.error,
                    )
                }
                refreshMinutes(booking)
            }
    }

    fun refreshMinutes(booking: Booking) {
        val current = state.value
        if (current.detailId != booking.id || current.detail != booking || current.writing ||
            booking.status !in setOf("APPROVED", "COMPLETED") || !permissions.hasAny("booking.view") ||
            minutesJob?.isActive == true
        ) return
        minutesJob = viewModelScope.launch {
            mutable.update { it.copy(refreshingMinutes = true) }
            for (attempt in 0..4) {
                val result = repository.minutes(session, booking)
                mutable.update {
                    if (it.detail == booking && it.detailId == booking.id) it.copy(minutes = result) else it
                }
                val status = (result as? ApiResult.Success)?.value?.status
                if (attempt == 4 || status !in setOf(PublicationStatus.QUEUED, PublicationStatus.PROCESSING))
                    break
                kotlinx.coroutines.delay(2000L shl attempt)
            }
            mutable.update { it.copy(refreshingMinutes = false) }
        }
    }

    suspend fun readMinutes(booking: Booking, file: BookingMinutes): ApiResult<ByteArray> {
        val current = state.value
        if (!permissions.hasAny("booking.view") || current.detail != booking ||
            current.detailId != booking.id || (current.minutes as? ApiResult.Success)?.value != file
        ) return ApiResult.Failure(ApiError.FORBIDDEN)
        return repository.minutesFile(session, booking, file)
    }

    fun canEdit(booking: Booking) =
        permissions.hasAny("booking.edit") &&
            booking.requesterId == userId &&
            booking.status == "CHANGES_REQUESTED"

    fun canCancel(booking: Booking) = canCancelBooking(permissions, booking, userId)

    fun clearSelection() {
        if (!state.value.writing) mutable.update { it.copy(selected = emptyMap()) }
    }

    fun select(booking: Booking) {
        if (
            state.value.writing ||
                state.value.handled ||
                !(if (state.value.queue) booking.status == "SUBMITTED" else canCancel(booking))
        )
            return
        mutable.update {
            it.copy(
                selected =
                    it.selected.toMutableMap().apply {
                        if (containsKey(booking.id)) remove(booking.id)
                        else put(booking.id, booking)
                    },
                results = emptyMap(),
            )
        }
    }

    fun applyDecision(action: String, comment: String) {
        val current = state.value
        if (current.writing || current.loading) return
        val rows = current.detail?.let { listOf(it) } ?: current.selected.values.toList()
        if (rows.isEmpty()) return
        if (action == "CANCEL") {
            if (rows.any { !canCancel(it) } || comment.trim().length !in 2..500) return
        } else if (
            action !in setOf("APPROVE", "REJECT", "REQUEST_CHANGES") ||
                !permissions.hasAny("booking.approve")
        )
            return
        mutable.update { it.copy(writing = true, error = null, results = emptyMap()) }
        viewModelScope.launch {
            val results = linkedMapOf<String, ApiResult<Unit>>()
            for (row in rows) {
                val result =
                    if (action == "CANCEL") repository.cancel(session, row, comment)
                    else repository.decide(session, row, action, comment)
                results[row.code ?: row.id] = result
            }
            mutable.update { it.copy(writing = false, selected = emptyMap()) }
            if (current.detailId != null) open(current.detailId) else list()
            mutable.update { it.copy(results = results) }
        }
    }
}

internal fun List<TimelineItem>.chronological(): List<TimelineItem> {
    val dated = map { event ->
        val time = try {
            java.time.Instant.parse(event.createdAt)
        } catch (_: java.time.DateTimeException) {
            return asReversed()
        }
        event to time
    }
    return dated.sortedBy { it.second }.map { it.first }
}

internal fun canCancelBooking(permissions: PermissionPolicy, booking: Booking, userId: String) =
    permissions.hasAny("booking.cancel") &&
        // For older API responses, retain the owner-only behavior.
        (booking.canCancel ?: (booking.requesterId == userId)) &&
        booking.status in setOf("DRAFT", "SUBMITTED", "CHANGES_REQUESTED", "APPROVED")
