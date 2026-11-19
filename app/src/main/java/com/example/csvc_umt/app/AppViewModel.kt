package com.example.csvc_umt.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.csvc_umt.core.network.ApiError
import com.example.csvc_umt.core.network.ApiResult
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.core.session.SessionStore
import com.example.csvc_umt.feature.account.data.PermissionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AccessStatus {
    CONFIGURATION_REQUIRED,
    SIGNED_OUT,
    LOADING,
    READY,
    ERROR,
}

data class AppState(
    val generation: Long = 0,
    val status: AccessStatus = AccessStatus.SIGNED_OUT,
    val permissions: PermissionPolicy = PermissionPolicy(),
    val error: ApiError? = null,
)

class AppViewModel(
    private val sessions: SessionStore,
    private val repository: PermissionRepository?,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AppState())
    val state = mutableState.asStateFlow()
    private val reload = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            combine(sessions.session, reload) { session, _ -> session }
                .collectLatest { session -> loadPermissions(session) }
        }
    }

    private suspend fun loadPermissions(session: Session) {
        if (repository == null) {
            mutableState.value = AppState(session.generation, AccessStatus.CONFIGURATION_REQUIRED)
            return
        }
        if (!session.isSignedIn) {
            mutableState.value = AppState(session.generation, AccessStatus.SIGNED_OUT)
            return
        }
        val previous = mutableState.value
        if (previous.generation != session.generation || previous.status != AccessStatus.READY) {
            mutableState.value = AppState(session.generation, AccessStatus.LOADING)
        }
        val result = repository.load(session)
        if (!sessions.isCurrent(session)) return
        when (result) {
            is ApiResult.Success ->
                mutableState.value = AppState(session.generation, AccessStatus.READY, result.value)
            is ApiResult.Failure -> {
                if (result.error == ApiError.UNAUTHORIZED) {
                    sessions.clear(session)
                } else {
                    mutableState.value =
                        AppState(session.generation, AccessStatus.ERROR, error = result.error)
                }
            }
        }
    }

    fun retry() {
        reload.update { it + 1 }
    }
}
