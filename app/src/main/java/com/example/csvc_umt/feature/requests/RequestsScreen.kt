package com.example.csvc_umt.feature.requests

import com.microsoft.fluentui.tokenized.controls.Button as FluentButton
import com.microsoft.fluentui.tokenized.controls.CheckBox
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.csvc_umt.R
import com.example.csvc_umt.core.network.ApiResult
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.requests.data.Booking
import com.example.csvc_umt.feature.requests.data.BookingPeriod
import com.example.csvc_umt.feature.rooms.rangeLabel

private val statusLabels =
    mapOf(
        "DRAFT" to R.string.status_draft,
        "SUBMITTED" to R.string.status_submitted,
        "CHANGES_REQUESTED" to R.string.status_changes_requested,
        "APPROVED" to R.string.status_approved,
        "COMPLETED" to R.string.status_completed,
        "REJECTED" to R.string.status_rejected,
        "CANCELLED" to R.string.status_cancelled,
    )

// The bookings API filters by one status at a time, so this tab always has one selected.
private val handledStatuses = listOf("APPROVED", "COMPLETED", "REJECTED")

@Composable
internal fun BookingStatus(status: String) {
    val colors = MaterialTheme.colorScheme
    val (background, foreground) =
        when (status) {
            "APPROVED",
            "COMPLETED" -> colors.primaryContainer to colors.onPrimaryContainer
            "SUBMITTED",
            "CHANGES_REQUESTED" -> colors.tertiaryContainer to colors.onTertiaryContainer
            "REJECTED",
            "CANCELLED" -> colors.errorContainer to colors.onErrorContainer
            else -> colors.surfaceVariant to colors.onSurfaceVariant
        }
    StatusLabel(statusLabels[status]?.let { stringResource(it) } ?: status, background, foreground)
}

@Composable
internal fun BookingRow(
    booking: Booking,
    selected: Boolean? = null,
    toggle: (() -> Unit)? = null,
    open: () -> Unit,
) {
    val purpose = booking.purpose?.takeIf(String::isNotBlank)
    ListRow(open, selected = selected == true) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val room = booking.resourceName?.takeIf(String::isNotBlank)
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        room ?: purpose ?: booking.code ?: stringResource(R.string.rooms_unnamed),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    BookingStatus(booking.status)
                }
                Text(
                    rangeLabel(booking.startAt, booking.endAt),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (room != null && purpose != null && purpose != room) SupportingText(purpose)
                OccurrenceLabel(booking)
                if (booking.pendingChangeRequest) {
                    Text(
                        stringResource(R.string.ui_change_pending),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            if (selected != null && toggle != null) CheckBox(checked = selected, onCheckedChanged = { toggle() })
            else UiIcon(R.drawable.ic_arrow)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookingFilters(
    state: RequestsState,
    apply: (BookingPeriod, String?) -> Unit,
) {
    var expanded by remember(state.handled) { mutableStateOf(false) }
    if (state.handled) {
        Box {
            TextButton(onClick = { expanded = true }, enabled = !state.writing) {
                Text(stringResource(statusLabels.getValue(state.status ?: handledStatuses.first())))
                Spacer(Modifier.width(4.dp))
                UiIcon(R.drawable.ic_dropdown)
            }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                handledStatuses.forEach { status ->
                    DropdownMenuItem(
                        text = { Text(stringResource(statusLabels.getValue(status))) },
                        onClick = {
                            expanded = false
                            apply(BookingPeriod.ALL, status)
                        },
                    )
                }
            }
        }
        return
    }
    val periods = mapOf(
        BookingPeriod.ALL to R.string.ui_all_dates,
        BookingPeriod.UPCOMING to R.string.ui_upcoming,
        BookingPeriod.PAST to R.string.ui_past,
    )
    val statuses = listOf(null) + statusLabels.keys
    val periodNames = periods.mapValues { stringResource(it.value) }
    val statusNames = statuses.associateWith { stringResource(statusLabels[it] ?: R.string.rooms_all) }
    val active = state.status != null || state.period != BookingPeriod.ALL
    TextButton(onClick = { expanded = true }, enabled = !state.writing) {
        Text(stringResource(R.string.booking_filters))
        Spacer(Modifier.width(4.dp))
        UiIcon(R.drawable.ic_dropdown)
    }
    if (expanded) {
        var period by remember { mutableStateOf(state.period) }
        var status by remember { mutableStateOf(state.status) }
        ModalBottomSheet(
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SectionHeading(stringResource(R.string.booking_period))
                ChoiceMenu(
                    periodNames.getValue(period),
                    periods.keys.toList(),
                    { periodNames.getValue(it) },
                ) { period = it }
                SectionHeading(stringResource(R.string.request_status))
                ChoiceMenu(
                    stringResource(statusLabels[status] ?: R.string.rooms_all),
                    statuses,
                    { statusNames.getValue(it) },
                ) { status = it }
                PrimaryAction(stringResource(R.string.booking_apply)) {
                    expanded = false
                    apply(period, status)
                }
                if (active || period != BookingPeriod.ALL || status != null)
                    TextButton(
                        onClick = {
                            expanded = false
                            apply(BookingPeriod.ALL, null)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.booking_reset)) }
            }
        }
    }
}

@Composable
private fun BookingEmpty(message: Int, create: (() -> Unit)?, clear: (() -> Unit)?) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painterResource(if (clear != null) R.drawable.ic_search else R.drawable.ic_calendar),
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(stringResource(message), style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center)
        if (clear != null)
            TextButton(clear) { Text(stringResource(R.string.booking_clear)) }
        else if (create != null)
            Box(Modifier.widthIn(max = 220.dp)) {
                PrimaryAction(stringResource(R.string.ui_new_booking), action = create)
            }
    }
}

@Composable
internal fun RequestsScreen(
    model: RequestsViewModel,
    openingModel: OpeningViewModel?,
    canApprove: Boolean,
    findRoom: (() -> Unit)? = null,
    changes: (Booking) -> Unit,
    edit: (Booking) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(openingModel, lifecycle) {
        if (openingModel != null) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            openingModel.observe()
        }
    }
    val openings = openingModel?.state?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(openings?.opened) {
        if (openings?.opened != null) {
            model.state.value.detailId?.let(model::open) ?: model.list()
        }
    }
    if (openingModel != null && openings != null &&
        (openings.inQueue || openings.target != null || openings.opened != null)
    ) {
        OpeningScreen(openings, openingModel, model::open)
        return
    }
    val detail = state.detailId != null
    var query by remember(state.queue, state.handled) { mutableStateOf(state.query) }
    var selecting by
        remember(state.queue, state.handled, state.detailId) { mutableStateOf(false) }
    var decision by remember(state.detailId, state.queue) { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val back = { if (!state.writing) model.list() }
    BackHandler(detail, onBack = back)
    LaunchedEffect(
        state.detailId,
        state.page,
        state.queue,
        state.handled,
        state.query,
        state.status,
        state.period,
    ) {
        listState.scrollToItem(0)
    }

    val personal = !state.queue && !state.handled
    val filtered = state.query.isNotBlank() || (personal &&
        (state.period != BookingPeriod.ALL || state.status != null))
    val empty = !detail && !state.loading && state.error == null && state.items.isEmpty()
    val create = findRoom?.takeIf { personal && !detail && !selecting && !state.writing }
    val showTools = filtered || state.handled || state.items.isNotEmpty() || state.page > 1
    fun clearFilters() {
        query = ""
        selecting = false
        model.list(search = "", page = 1, period = BookingPeriod.ALL,
            status = if (state.handled) handledStatuses.first() else null)
    }

    Column(Modifier.fillMaxSize()) {
        if (!detail && canApprove) {
            SectionTabs(
                listOf(R.string.request_mine_tab, R.string.request_queue, R.string.request_handled),
                selected = if (state.handled) 2 else if (state.queue) 1 else 0,
                enabled = !state.writing,
            ) { index ->
                val handled = index == 2
                model.list(index == 1, "", 1, if (handled) handledStatuses.first() else null,
                    period = BookingPeriod.ALL, handled = handled)
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (detail) item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BackAction(back, enabled = !state.writing)
                    Spacer(Modifier.weight(1f))
                    state.detail?.let { BookingStatus(it.status) }
                }
            }
            if (openingModel != null && openings != null && !state.writing) {
                openings.error?.let { item { FailurePanel(it, openingModel::reload) } }
                if (!detail && openings.slots.isNotEmpty()) {
                    item {
                        ListRow(openingModel::queue) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.open_count, openings.slots.size),
                                    Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                UiIcon(R.drawable.ic_arrow)
                            }
                        }
                    }
                }
            }
            if (!detail && showTools) item {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            SearchControl(
                                query,
                                { if (it.length <= 160) query = it },
                                stringResource(R.string.booking_search_short),
                            ) { model.list(search = query, page = 1) }
                        }
                        if (!state.queue) BookingFilters(state) { period, status ->
                            selecting = false
                            model.list(search = query, page = 1, period = period, status = status)
                        }
                    }
                    val canSelect = !state.handled && state.items.any {
                        if (state.queue) it.status == "SUBMITTED" else model.canCancel(it)
                    }
                    if (personal && (state.status != null || state.period != BookingPeriod.ALL) || canSelect) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val summary = listOfNotNull(
                                when (state.period) {
                                    BookingPeriod.UPCOMING -> stringResource(R.string.ui_upcoming)
                                    BookingPeriod.PAST -> stringResource(R.string.ui_past)
                                    BookingPeriod.ALL -> null
                                },
                                statusLabels[state.status]?.let { stringResource(it) },
                            )
                            Box(Modifier.weight(1f)) {
                                if (summary.isNotEmpty()) SupportingText(summary.joinToString(" · "))
                            }
                            if (canSelect) TextButton(
                                onClick = {
                                    selecting = !selecting
                                    if (!selecting) model.clearSelection()
                                },
                                enabled = !state.writing,
                            ) {
                                Text(stringResource(if (selecting) R.string.booking_stop_select
                                    else R.string.ui_select_multiple))
                            }
                        }
                    }
                }
            }
            if (state.loading || state.writing)
                item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.error?.let { error ->
                item { FailurePanel(error) { state.detailId?.let(model::open) ?: model.list() } }
            }
            if (state.results.isNotEmpty())
                item {
                    ContentSection {
                        SectionHeading(stringResource(R.string.ui_action_results))
                        for ((code, result) in state.results) {
                            InfoLine(
                                code,
                                stringResource(
                                    if (result is ApiResult.Failure) errorMessage(result.error)
                                    else R.string.request_completed
                                ),
                            )
                        }
                    }
                }
            if (!detail) {
                if (empty) item {
                    Box(Modifier.fillMaxWidth().padding(top = if (showTools) 40.dp else 96.dp),
                        contentAlignment = Alignment.Center) {
                        BookingEmpty(
                            message = when {
                                filtered -> R.string.request_empty
                                state.queue -> R.string.booking_queue_empty
                                state.handled -> R.string.request_empty
                                else -> R.string.ui_no_personal_bookings
                            },
                            create = create,
                            clear = if (filtered) ::clearFilters else null,
                        )
                    }
                }
                items(state.items, key = { it.id }) { row ->
                    val canSelect =
                        selecting &&
                            (if (state.queue) row.status == "SUBMITTED" else model.canCancel(row))
                    BookingRow(
                        row,
                        if (canSelect) row.id in state.selected else null,
                        { model.select(row) },
                    ) {
                        if (canSelect) model.select(row) else model.open(row.id)
                    }
                }
                item {
                    PageControls(state.page, state.pages, !state.loading && !state.writing) {
                        model.list(page = it)
                    }
                }
            } else
                state.detail?.let { booking ->
                    item {
                        ContentSection {
                            Text(
                                booking.resourceName?.takeIf(String::isNotBlank)
                                    ?: stringResource(R.string.nav_rooms),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            booking.locationName?.takeIf(String::isNotBlank)?.let { SupportingText(it) }
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                UiIcon(R.drawable.ic_calendar)
                                Text(rangeLabel(booking.startAt, booking.endAt),
                                    style = MaterialTheme.typography.titleMedium)
                            }
                            OccurrenceLabel(booking)
                            booking.purpose?.takeIf(String::isNotBlank)?.let {
                                InfoLine(stringResource(R.string.request_purpose), it)
                            }
                            booking.participants?.let {
                                InfoLine(stringResource(R.string.request_participants), it.toString())
                            }
                            booking.code?.takeIf(String::isNotBlank)?.let {
                                InfoLine(stringResource(R.string.ui_booking_reference), it)
                            }
                            val reason = booking.cancellationReason ?: booking.decisionComment
                            if (!reason.isNullOrBlank() && state.timeline.none { it.reason == reason }) {
                                InfoLine(stringResource(R.string.request_reason), reason)
                            }
                            booking.roomOpenedAt?.let { time ->
                                if (state.timeline.none { it.action in openingActions }) {
                                    InfoLine(stringResource(R.string.open_time), localTime(time))
                                }
                            }
                        }
                    }
                    if (!state.writing && !state.loading && openingModel != null) {
                        openings?.slots?.firstOrNull {
                            it.booking.id == booking.id && it.booking.version == booking.version &&
                                "OPEN_ROOM" in booking.allowedActions && booking.roomOpenedAt == null
                        }?.let { slot ->
                            item {
                                PrimaryAction(stringResource(R.string.open_room)) { openingModel.select(slot) }
                            }
                        }
                    }
                    state.minutes?.let { result ->
                        item(key = "minutes-" + booking.id) {
                            MinutesSection(booking, result, model, state.refreshingMinutes)
                        }
                    }
                    if (!state.writing && !state.loading) {
                        item {
                            Column(Modifier.fillMaxWidth()) {
                                if (model.canEdit(booking))
                                    PrimaryAction(stringResource(R.string.reserve_edit)) { edit(booking) }
                                TextButton({ changes(booking) }) {
                                    Text(stringResource(R.string.change_history))
                                }
                                if (model.canCancel(booking)) {
                                    TextButton(
                                        onClick = { decision = "CANCEL" },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                    ) {
                                        Text(stringResource(R.string.request_cancel), Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                    bookingProgress(state) { decision = it }
                }
        }
        if (create != null && !state.loading && (!empty || filtered))
            ActionBar { PrimaryAction(stringResource(R.string.ui_new_booking), action = create) }
        if (!detail && state.selected.isNotEmpty())
            ActionBar {
                Text(
                    stringResource(R.string.ui_selected_count, state.selected.size),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (state.queue) DecisionButtons(!state.writing) { decision = it }
                else
                    PrimaryAction(stringResource(R.string.request_cancel), !state.writing) {
                        decision = "CANCEL"
                    }
            }
    }
    decision?.let { action ->
        var reason by remember(action) { mutableStateOf("") }
        val required = action != "APPROVE" || state.tasks.any { it.override }
        AlertDialog(
            onDismissRequest = { decision = null },
            title = { Text(stringResource(decisionLabel(action))) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.detail?.let { Text(it.code ?: it.id) }
                    if (state.detail == null)
                        Text(stringResource(R.string.ui_selected_count, state.selected.size))
                    OutlinedTextField(
                        reason,
                        { if (it.length <= 500) reason = it },
                        Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.request_reason)) },
                        minLines = 2,
                    )
                }
            },
            confirmButton = {
                FluentButton(
                    text = stringResource(R.string.request_confirm),
                    onClick = {
                        decision = null
                        model.applyDecision(action, reason)
                    },
                    enabled =
                        !state.writing &&
                            (reason.trim().length >= 2 || (!required && reason.isBlank())),
                )
            },
            dismissButton = {
                TextButton({ decision = null }) { Text(stringResource(R.string.request_dismiss)) }
            },
        )
    }
}

internal fun decisionLabel(action: String) =
    when (action) {
        "APPROVE" -> R.string.request_approve
        "REJECT" -> R.string.request_reject
        "REQUEST_CHANGES" -> R.string.request_return
        else -> R.string.request_cancel
    }

internal fun localTime(iso: String): String =
    try {
        java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
            .format(java.time.Instant.parse(iso))
    } catch (_: java.time.DateTimeException) {
        iso
    }
