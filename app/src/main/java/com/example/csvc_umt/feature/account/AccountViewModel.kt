package com.example.csvc_umt.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.*
import com.example.csvc_umt.feature.account.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal data class AccountState(
    val busy: Boolean = false,
    val profile: AccountProfile? = null,
    val generation: Long = -1,
    val error: ApiError? = null,
)

internal class AccountViewModel(
    private val repository: AccountRepository?,
    private val sessions: SessionStore,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AccountState())
    val state = mutableState.asStateFlow()
    private val reload = MutableStateFlow(0)

    init {
        if (repository != null)
            viewModelScope.launch {
                runAction { repository.restore() }
                combine(sessions.session, reload) { session, _ -> session }
                    .collectLatest { session ->
                        mutableState.update {
                            it.copy(profile = null, generation = session.generation)
                        }
                        if (session.isSignedIn) {
                            when (val result = repository.profile(session)) {
                                is ApiResult.Success ->
                                    mutableState.update {
                                        it.copy(profile = result.value, error = null)
                                    }
                                is ApiResult.Failure ->
                                    mutableState.update { it.copy(error = result.error) }
                            }
                        }
                    }
            }
    }

    fun retryProfile() {
        reload.update { it + 1 }
    }

    fun login(login: String, password: String) = launchAction { repo, _ ->
        repo.login(login, password)
    }

    fun logout() = launchAction { repo, session -> repo.logout(session) }

    fun password(old: String, new: String) = launchAction { repo, session ->
        if (mutableState.value.profile?.allowedActions?.contains("auth.password.change") == true)
            repo.password(session, old, new)
        else ApiResult.Failure(ApiError.FORBIDDEN)
    }

    private fun launchAction(action: suspend (AccountRepository, Session) -> ApiResult<Unit>) {
        val repo = repository ?: return
        if (mutableState.value.busy) return
        val session = sessions.session.value
        viewModelScope.launch { runAction { action(repo, session) } }
    }

    private suspend fun runAction(action: suspend () -> ApiResult<Unit>) {
        mutableState.update { it.copy(busy = true, error = null) }
        try {
            val result = action()
            mutableState.update { it.copy(error = (result as? ApiResult.Failure)?.error) }
        } finally {
            mutableState.update { it.copy(busy = false) }
        }
    }
}
