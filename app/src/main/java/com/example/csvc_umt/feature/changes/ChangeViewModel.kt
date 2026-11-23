package com.example.csvc_umt.feature.changes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.changes.data.*
import com.example.csvc_umt.feature.requests.data.*
import com.example.csvc_umt.feature.reservation.data.*
import com.example.csvc_umt.feature.rooms.data.Room
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

internal data class ChangeState(
    val booking: Booking,
    val rows: List<ChangeRequest> = emptyList(),
    val selected: ChangeRequest? = null,
    val context: ChangeContext? = null,
    val options: List<Room> = emptyList(),
    val canEditTarget: Boolean = false,
    val busy: Boolean = false,
    val writing: Boolean = false,
    val error: ApiError? = null,
    val submitted: Boolean = false,
    val purpose: Purpose? = null,
    val uploads: Int = 0,
)

internal class ChangeViewModel(
    private val repo: ChangeRepository,
    private val bookings: BookingRepository,
    private val forms: ReservationRepository,
    private val session: Session,
    booking: Booking,
    val userId: String,
    val policy: PermissionPolicy,
) : ViewModel() {
    private val mutable = MutableStateFlow(ChangeState(booking))
    val state = mutable.asStateFlow()
    private var read: Job? = null
    private var optionsRead: Job? = null
    private var lastIntent: Pair<String, JsonObject>? = null
    private var key = ""

    init {
        reload()
    }

    fun reload() {
        if (state.value.writing) return
        read?.cancel()
        optionsRead?.cancel()
        mutable.update {
            it.copy(
                busy = true,
                error = null,
                selected = null,
                context = null,
                canEditTarget = false,
                rows = emptyList(),
            )
        }
        read =
            viewModelScope.launch {
                val id = state.value.booking.id
                val detail = bookings.detail(session, id)
                if (detail is ApiResult.Failure) {
                    fail(detail)
                    return@launch
                }
                val current = (detail as ApiResult.Success).value
                val changes = repo.list(session, id)
                if (changes is ApiResult.Failure) {
                    fail(changes)
                    return@launch
                }
                mutable.update {
                    it.copy(
                        booking = current,
                        rows = (changes as ApiResult.Success).value,
                        busy = false,
                    )
                }
                if (current.status == "APPROVED" && policy.hasAny("booking.edit")) options("")
            }
    }

    fun options(query: String) {
        optionsRead?.cancel()
        optionsRead =
            viewModelScope.launch {
                when (val result = repo.options(session, state.value.booking.id, query)) {
                    is ApiResult.Success ->
                        mutable.update { it.copy(options = result.value, canEditTarget = true) }
                    is ApiResult.Failure ->
                        mutable.update {
                            it.copy(
                                options = emptyList(),
                                canEditTarget = false,
                                error = result.error,
                            )
                        }
                }
            }
    }

    fun loadForm() {
        if (state.value.purpose != null) return
        viewModelScope.launch {
            when (val result = forms.purposes(session, state.value.booking.id)) {
                is ApiResult.Success ->
                    mutable.update { it.copy(purpose = result.value.singleOrNull()) }
                is ApiResult.Failure -> fail(result)
            }
        }
    }

    suspend fun upload(uri: android.net.Uri): ApiResult<Attachment> {
        if (!policy.hasAny("booking.create")) return ApiResult.Failure(ApiError.FORBIDDEN)
        mutable.update { it.copy(uploads = it.uploads + 1) }
        return try {
            forms.upload(session, uri)
        } finally {
            mutable.update { it.copy(uploads = it.uploads - 1) }
        }
    }

    fun select(request: ChangeRequest) {
        if (state.value.writing) return
        read?.cancel()
        mutable.update {
            it.copy(
                selected = request,
                context = null,
                busy = true,
                error = null,
                submitted = false,
            )
        }
        read =
            viewModelScope.launch {
                when (val result = repo.context(session, state.value.booking.id, request)) {
                    is ApiResult.Failure -> fail(result)
                    is ApiResult.Success ->
                        mutable.update { it.copy(context = result.value, busy = false) }
                }
            }
    }

    fun send(payload: JsonObject, previous: ChangeRequest?) {
        val s = state.value
        if (
            s.writing ||
                s.busy ||
                s.uploads > 0 ||
                !s.canEditTarget ||
                s.booking.status != "APPROVED"
        )
            return
        if (
            previous != null &&
                (previous.requestedBy != userId ||
                    previous.status != "CHANGES_REQUESTED" ||
                    previous.operation != null)
        )
            return
        val body = buildJsonObject {
            payload.forEach { (k, v) -> put(k, v) }
            put("expectedBookingVersion", s.booking.version)
            previous?.let { put("version", it.version) }
        }
        mutate("send/" + (previous?.id ?: s.booking.id), body) {
            repo.send(session, s.booking.id, it, previous)
        }
    }

    fun decide(task: DecisionTask, action: String, comment: String) {
        val s = state.value
        val request = s.selected ?: return
        if (
            s.writing ||
                s.busy ||
                !policy.hasAny("booking.approve") ||
                task !in s.context?.decisionTasks.orEmpty()
        )
            return
        if (action !in listOf("APPROVE", "REJECT", "REQUEST_CHANGES")) return
        if ((task.override || action != "APPROVE") && comment.trim().length < 2) return
        val body = buildJsonObject {
            put("workflowTaskId", task.taskId)
            put("version", request.version)
            put("action", action)
            if (comment.isNotBlank()) put("comment", comment.trim())
        }
        mutate("decide/" + request.id, body) { repo.decide(session, request, it) }
    }

    private fun mutate(
        target: String,
        body: JsonObject,
        send: suspend (JsonObject) -> ApiResult<Unit>,
    ) {
        if (lastIntent != (target to body)) {
            key = UUID.randomUUID().toString()
            lastIntent = target to body
        }
        mutable.update { it.copy(writing = true, error = null, submitted = false) }
        viewModelScope.launch {
            val result = send(JsonObject(body + ("idempotencyKey" to JsonPrimitive(key))))
            mutable.update { it.copy(writing = false, submitted = result is ApiResult.Success) }
            if (result is ApiResult.Failure) fail(result)
            else {
                lastIntent = null
                reload()
            }
        }
    }

    private fun fail(result: ApiResult.Failure) {
        mutable.update { it.copy(busy = false, error = result.error) }
    }
}
