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

