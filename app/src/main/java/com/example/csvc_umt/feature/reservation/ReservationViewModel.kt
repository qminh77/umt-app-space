package com.example.csvc_umt.feature.reservation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.reservation.data.*
import com.example.csvc_umt.feature.rooms.data.*
import java.util.UUID
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

internal data class ReservationState(
    val purposes: List<Purpose> = emptyList(),
    val organizations: List<Lookup> = emptyList(),
    val busy: Boolean = true,
    val uploads: Int = 0,
    val error: ApiError? = null,
    val receipt: Receipt? = null,
    val conflict: Boolean = false,
    val conflictReasons: List<String> = emptyList(),
    val alternatives: List<Room> = emptyList(),
    val alternativeTimes: List<TimeRange> = emptyList(),
    val policyError: String? = null,
    val savedVersion: Version? = null,
)

internal class ReservationViewModel(
    private val repo: ReservationRepository,
    private val rooms: RoomsRepository,
    private val session: Session,
    target: EditorTarget,
) : ViewModel() {
    val editing = target.booking
    val draft = ReservationDraft(target)
    private val mutable = MutableStateFlow(ReservationState())
    val state = mutable.asStateFlow()
    private var lastBody: JsonObject? = null
    private var lastKey = ""
    private var savedBody: JsonObject? = null

    init {
        load()
    }

    fun load() {
        mutable.value = ReservationState()
        viewModelScope.launch {
            when (val result = repo.purposes(session, editing?.id)) {
                is ApiResult.Failure -> fail(result)
                is ApiResult.Success ->
                    mutable.update { it.copy(purposes = result.value, busy = false) }
            }
        }
    }

    fun organizations() {
        if (state.value.organizations.isNotEmpty()) return
        viewModelScope.launch {
            when (val result = repo.organizations(session)) {
                is ApiResult.Failure -> mutable.update { it.copy(error = result.error) }
                is ApiResult.Success -> mutable.update { it.copy(organizations = result.value) }
            }
        }
    }

    suspend fun upload(uri: android.net.Uri): ApiResult<Attachment> {
        mutable.update { it.copy(uploads = it.uploads + 1) }
        return try {
            repo.upload(session, uri)
        } finally {
            mutable.update { it.copy(uploads = it.uploads - 1) }
        }
    }

    fun clearPreflight() {
        mutable.update {
            it.copy(
                error = null,
                policyError = null,
                conflict = false,
                conflictReasons = emptyList(),
                alternatives = emptyList(),
                alternativeTimes = emptyList(),
            )
        }
    }

    fun send(
        room: Room,
        range: TimeRange,
        purpose: Purpose,
        participants: Int,
        detail: String,
        orgId: String?,
        form: JsonObject,
        recurrence: JsonObject?,
        locale: String,
    ) {
        if (
            state.value.busy ||
                state.value.uploads > 0 ||
                state.value.receipt != null ||
                purpose !in state.value.purposes
        )
            return
        val previous = savedBody
        val body = buildJsonObject {
            put("resourceId", room.id)
            put("startAt", range.startAt)
            put("endAt", range.endAt)
            put("participants", participants)
            if (detail.isNotBlank() || editing != null) put("purpose", detail.trim())
            if (form.isNotEmpty() || editing != null) put("formData", form)
            if (editing == null) {
                put("bookingPurposeKey", purpose.key)
                put("locale", locale)
                if (orgId != null && purpose.settings.requireOrg) put("orgId", orgId)
                if (recurrence != null) put("recurrence", recurrence)
            }
        }
        val retryCreate = editing == null && lastBody == body && lastKey.isNotEmpty()
        mutable.update {
            it.copy(
                busy = true,
                error = null,
                policyError = null,
                conflict = false,
                conflictReasons = emptyList(),
                alternatives = emptyList(),
                alternativeTimes = emptyList(),
            )
        }
        viewModelScope.launch {
            // Replaying an identical create must reach the server idempotency ledger even if its
            // own slot is now busy.
            if (!retryCreate && editing == null) {
                when (val check = rooms.check(session, room.id, range)) {
                    is ApiResult.Failure -> {
                        fail(check)
                        return@launch
                    }
                    is ApiResult.Success ->
                        if (check.value.hasConflict) {
                            val alternatives = rooms.alternatives(session, room.id, range)
                            mutable.update {
                                it.copy(
                                    busy = false,
                                    conflict = true,
                                    conflictReasons =
                                        check.value.conflicts
                                            .map { reason -> reason.code }
                                            .distinct(),
                                    alternatives =
                                        (alternatives as? ApiResult.Success)
                                            ?.value
                                            ?.alternativeRooms
                                            .orEmpty(),
                                    alternativeTimes =
                                        (alternatives as? ApiResult.Success)
                                            ?.value
                                            ?.alternativeTimeSlots
                                            .orEmpty(),
                                    error = (alternatives as? ApiResult.Failure)?.error,
                                )
                            }
                            return@launch
                        }
                }
                val policy =
                    repo.policy(
                        session,
                        buildJsonObject {
                            put("purposeKey", purpose.key)
                            put("startAt", range.startAt)
                            put("endAt", range.endAt)
                            put("participants", participants)
                            recurrence?.get("count")?.let { put("recurrenceCount", it) }
                        },
                    )
                if (policy is ApiResult.Failure) {
                    fail(policy)
                    return@launch
                }
                val violation = (policy as ApiResult.Success).value.violation
                if (violation != null) {
                    mutable.update { it.copy(busy = false, policyError = violation.code) }
                    return@launch
                }
            }
            val result =
                if (editing == null) {
                    if (lastBody != body) {
                        lastBody = body
                        lastKey = UUID.randomUUID().toString()
                    }
                    repo.create(session, lastKey, body)
                } else {
                    val version = state.value.savedVersion
                    if (version == null || body != savedBody) {
                        val baseline =
                            previous
                                ?: buildJsonObject {
                                    put("resourceId", editing.resourceId)
                                    put(
                                        "startAt",
                                        java.time.Instant.parse(editing.startAt).toString(),
                                    )
                                    put("endAt", java.time.Instant.parse(editing.endAt).toString())
                                    put("participants", editing.participants)
                                    put("purpose", editing.purpose.orEmpty())
                                    put(
                                        "formData",
                                        editableValues(
                                            purpose.fields,
                                            editing.formData ?: JsonObject(emptyMap()),
                                        ),
                                    )
                                }
                        val patch = buildJsonObject {
                            body.forEach { (key, value) ->
                                if (value != baseline[key]) put(key, value)
                            }
                            put("version", version?.version ?: editing.version)
                        }
                        val changed =
                            if (patch.size == 1)
                                ApiResult.Success(version ?: Version(editing.version))
                            else repo.update(session, editing.id, patch)
                        if (changed is ApiResult.Failure) {
                            fail(changed)
                            return@launch
                        }
                        savedBody = body
                        mutable.update {
                            it.copy(savedVersion = (changed as ApiResult.Success).value)
                        }
                    }
                    repo.submit(session, editing.id, requireNotNull(state.value.savedVersion))
                }
            when (result) {
                is ApiResult.Failure -> fail(result)
                is ApiResult.Success ->
                    mutable.update { it.copy(busy = false, receipt = result.value) }
            }
        }
    }

    private fun fail(result: ApiResult.Failure) {
        mutable.update { it.copy(busy = false, error = result.error) }
    }
}
