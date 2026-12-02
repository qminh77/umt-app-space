package com.example.csvc_umt.feature.notifications

import com.example.csvc_umt.core.network.ApiError
import com.example.csvc_umt.core.network.ApiResult
import com.example.csvc_umt.core.network.PageQuery
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.notifications.data.InboxNotice
import com.example.csvc_umt.feature.notifications.data.InboxPage
import com.example.csvc_umt.feature.notifications.data.NotificationRepository
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class InboxState(
    val items: List<InboxNotice> = emptyList(),
    val page: Int = 1,
    val pages: Int = 1,
    val unread: Int = 0,
    val unreadOnly: Boolean = false,
    val loading: Boolean = true,
    val busy: Boolean = false,
    val error: ApiError? = null,
)

internal class InboxModel(
    private val repository: NotificationRepository,
    private val session: Session,
    val policy: PermissionPolicy,
    private val scope: CoroutineScope,
    private val alerts: InboxAlerts,
) {
    private val stateFlow = MutableStateFlow(InboxState())
    val state = stateFlow.asStateFlow()
    private val requests = Mutex()
    private var latestNotice: Instant? = null
    private var hasBaseline = false

    suspend fun observe() {
        while (true) {
            requests.withLock {
                val current = stateFlow.value
                if (current.page == 1) {
                    load(1, current.unreadOnly, background = true)
                } else {
                    when (val result = repository.list(session, false, PageQuery(1))) {
                        is ApiResult.Success -> {
                            deliver(result.value)
                            stateFlow.value = current.copy(unread = result.value.unread)
                        }
                        is ApiResult.Failure -> if (result.error.revoked()) fail(result.error)
                    }
                }
            }
            delay(60_000)
        }
    }

    fun show(page: Int = stateFlow.value.page, unreadOnly: Boolean = stateFlow.value.unreadOnly) {
        if (stateFlow.value.busy) return
        scope.launch { requests.withLock { load(page, unreadOnly) } }
    }

    fun mark(item: InboxNotice) = mutate(item)
    fun markAll() = mutate(null)

    private fun mutate(item: InboxNotice?) {
        if (stateFlow.value.busy) return
        scope.launch {
            requests.withLock {
                val current = stateFlow.value
                if (item == null && current.items.none { it.canRead(policy) }) return@withLock
                if (item != null && current.items.none { it.id == item.id && it.canRead(policy) }) return@withLock
                stateFlow.value = current.copy(busy = true, error = null)
                val result = if (item == null) repository.readAll(session) else repository.read(session, item.id)
                when (result) {
                    is ApiResult.Success -> {
                        // Clear stale rows before reloading so a failed refresh cannot re-enable a completed action.
                        stateFlow.value = current.copy(items = emptyList(), loading = true, busy = true)
                        load(if (item == null) 1 else current.page, current.unreadOnly)
                    }
                    is ApiResult.Failure -> fail(result.error)
                }
            }
        }
    }

    private suspend fun load(page: Int, unreadOnly: Boolean, background: Boolean = false) {
        val previous = stateFlow.value
        if (!background) stateFlow.value = previous.copy(
            items = emptyList(), page = page, unreadOnly = unreadOnly, loading = true, busy = true, error = null,
        )
        when (val result = repository.list(session, unreadOnly, PageQuery(page))) {
            is ApiResult.Success -> {
                val data = result.value
                if (page > data.totalPages.coerceAtLeast(1)) {
                    load(data.totalPages.coerceAtLeast(1), unreadOnly, background)
                    return
                }
                if (page == 1) deliver(data)
                stateFlow.value = InboxState(data.items, page, data.totalPages, data.unread, unreadOnly, loading = false)
            }
            is ApiResult.Failure -> if (!background || previous.loading || result.error.revoked()) fail(result.error)
        }
    }

    private fun deliver(page: InboxPage) {
        if (page.unread == 0) alerts.cancel()
        val visibleUnread = page.items.mapNotNull { item ->
            if (item.readAt != null || !item.canView(policy)) null
            else item.createdAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
        }.maxOrNull()
        val previous = latestNotice
        if (hasBaseline && visibleUnread != null && (previous == null || visibleUnread > previous)) alerts.post(session)
        if (visibleUnread != null && (previous == null || visibleUnread > previous)) latestNotice = visibleUnread
        hasBaseline = true
    }

    private fun fail(error: ApiError) {
        stateFlow.value = stateFlow.value.let {
            if (error.revoked()) {
                alerts.cancel()
                it.copy(items = emptyList(), unread = 0, pages = 1, loading = false, busy = false, error = error)
            } else it.copy(loading = false, busy = false, error = error)
        }
    }

    private fun ApiError.revoked() = this == ApiError.FORBIDDEN || this == ApiError.UNAUTHORIZED
}
