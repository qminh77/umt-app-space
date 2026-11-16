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

