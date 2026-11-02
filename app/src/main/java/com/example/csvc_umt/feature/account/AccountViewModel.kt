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

