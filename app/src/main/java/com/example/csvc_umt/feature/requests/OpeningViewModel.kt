package com.example.csvc_umt.feature.requests

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.requests.data.*
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal data class OpeningState(
    val slots: List<Opening> = emptyList(),
    val inQueue: Boolean = false,
    val target: Opening? = null,
    val review: Handover? = null,
    val writing: Boolean = false,
    val error: ApiError? = null,
    val opened: Booking? = null,
    val loading: Boolean = false,
)

internal class OpeningViewModel(
    private val repository: OpeningRepository,
    private val session: Session,
    private val permissions: PermissionPolicy,
    val standalone: Boolean = false,
) : ViewModel() {
    private val mutable = MutableStateFlow(OpeningState(inQueue = standalone, loading = standalone))
    val state = mutable.asStateFlow()
    private var preparation: Job? = null
    private val refresh = MutableStateFlow(0)

    suspend fun observe() {
        if (!permissions.canOpenRooms()) return
        refresh.collectLatest {
            while (currentCoroutineContext().isActive) {
                // Expire local actions before waiting for another network round trip.
                mutable.update { old ->
                    val active = old.slots.filter { it.active(Instant.now()) }
                    if (!old.writing && old.target != null && old.target !in active)
                        OpeningState(active, old.inQueue, error = ApiError.CONFLICT)
                    else old.copy(slots = active)
                }
                val result = repository.available(session, permissions)
                val queue = (result as? ApiResult.Success)?.value
                val slots = queue?.slots.orEmpty()
                mutable.update { old ->
                    if (old.writing) old
                    else if (old.target != null && old.target !in slots)
                        OpeningState(slots, old.inQueue, error = (result as? ApiResult.Failure)?.error ?: ApiError.CONFLICT)
                    else old.copy(slots = slots, loading = false, error = old.error ?: if (old.inQueue)
                        (result as? ApiResult.Failure)?.error else null)
                }
                val boundary = listOfNotNull(queue?.nextStart, slots.minOfOrNull { it.until }).minOrNull()
                val wait = boundary?.let { Duration.between(Instant.now(), it).toMillis() + 1 }
                delay((wait ?: 30_000L).coerceIn(1L, 30_000L))
            }
        }
    }

    fun reload() {
        if (!state.value.writing) {
            mutable.update { it.copy(error = null) }
            refresh.update { it + 1 }
        }
    }

    fun queue() {
        if (state.value.slots.isNotEmpty()) mutable.update { it.copy(inQueue = true, error = null) }
    }

    fun select(slot: Opening) {
        val current = state.value
        if (current.writing || current.target != null || slot !in current.slots ||
            !slot.active(Instant.now())
        ) return
        mutable.update { it.copy(target = slot, review = null, error = null) }
        preparation = viewModelScope.launch {
            val result = repository.prepare(session, slot, permissions)
            if (state.value.target != slot) return@launch
            when (result) {
                is ApiResult.Success -> mutable.update { it.copy(review = result.value) }
                is ApiResult.Failure -> {
                    mutable.value = OpeningState(inQueue = current.inQueue, error = result.error)
                    refresh.update { it + 1 }
                }
            }
        }
    }

    fun back() {
        if (state.value.writing) return
        preparation?.cancel()
        mutable.update { OpeningState(it.slots, inQueue = standalone || (it.inQueue && it.target != null)) }
    }

    fun confirm(review: Handover, selected: Set<String>, note: String) {
        val current = state.value
        if (current.writing || review != current.review || current.target !in current.slots ||
            !review.opening.active(Instant.now())
        ) return
        mutable.update { it.copy(writing = true, error = null) }
        viewModelScope.launch {
            val result = repository.confirm(session, review, selected, note)
            mutable.value = when (result) {
                is ApiResult.Success -> OpeningState(inQueue = standalone, opened = review.opening.booking)
                is ApiResult.Failure -> OpeningState(inQueue = current.inQueue, error = result.error)
            }
            refresh.update { it + 1 }
        }
    }
}
