package com.example.csvc_umt.feature.requests

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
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
    DestinationCard(open, selected = selected == true) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconTile(R.drawable.ic_calendar, Modifier.align(Alignment.Top))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    purpose ?: booking.resourceName ?: booking.code ?: booking.id,
                    style = MaterialTheme.typography.titleMedium,
                )
                val identity =
                    listOfNotNull(
                            booking.resourceName?.takeIf { purpose != null },
                            booking.code?.takeIf { purpose != null || booking.resourceName != null },
                        )
                        .joinToString(" · ")
                if (identity.isNotEmpty()) SupportingText(identity)
                Text(
                    rangeLabel(booking.startAt, booking.endAt),
                    style = MaterialTheme.typography.bodyMedium,
                )
                BookingStatus(booking.status)
                OccurrenceLabel(booking)
                if (booking.pendingChangeRequest) {
                    Text(
                        stringResource(R.string.ui_change_pending),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            if (selected != null && toggle != null) Checkbox(selected, { toggle() })
            else UiIcon(R.drawable.ic_arrow)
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

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                PageHeading(
                    stringResource(
                        if (detail) R.string.ui_request_detail
                        else if (state.queue) R.string.request_queue
                        else if (state.handled) R.string.request_handled
                        else R.string.request_mine
                    ),
                    back = if (detail) back else null,
                )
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
            if (!detail)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (canApprove) {
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                listOf(
                                        R.string.request_mine_tab,
                                        R.string.request_queue,
                                        R.string.request_handled,
                                    )
                                    .forEachIndexed { index, label ->
                                        val queue = index == 1
                                        val handled = index == 2
                                        SegmentedButton(
                                            state.queue == queue && state.handled == handled,
                                            {
                                                model.list(
                                                    queue,
                                                    "",
                                                    1,
                                                    if (handled) handledStatuses.first() else null,
                                                    handled = handled,
                                                )
                                            },
                                            shape = SegmentedButtonDefaults.itemShape(index, 3),
                                            icon = {},
                                            enabled = !state.writing,
                                            label = { Text(stringResource(label)) },
                                        )
                                    }
                            }
                        }
                        if (!state.queue && !state.handled && findRoom != null) {
                            PrimaryAction(
                                stringResource(R.string.ui_new_booking),
                                icon = R.drawable.ic_booking,
                                action = findRoom,
                            )
                        }
                        SearchControl(
                            query,
                            { if (it.length <= 160) query = it },
                            stringResource(R.string.request_search),
                        ) {
                            model.list(search = query, page = 1)
                        }
                        if (state.handled)
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for (status in handledStatuses) {
                                    FilterChip(
                                        state.status == status,
                                        { model.list(search = query, page = 1, status = status) },
                                        label = {
                                            Text(stringResource(statusLabels.getValue(status)))
                                        },
                                        enabled = !state.writing,
                                    )
                                }
                            }
                        if (!state.queue && !state.handled) {
                            val periods =
                                listOf(
                                    R.string.ui_all_dates,
                                    R.string.ui_upcoming,
                                    R.string.ui_past,
                                )
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                BookingPeriod.entries.forEachIndexed { index, period ->
                                    SegmentedButton(
                                        state.period == period,
                                        { model.list(search = query, page = 1, period = period) },
                                        shape =
                                            SegmentedButtonDefaults.itemShape(index, periods.size),
                                        icon = {},
                                        enabled = !state.writing,
                                        label = { Text(stringResource(periods[index])) },
                                    )
                                }
                            }
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val labels =
                                    mapOf<String?, Int>(null to R.string.rooms_all) + statusLabels
                                for ((status, label) in labels) {
                                    FilterChip(
                                        state.status == status,
                                        { model.list(search = query, page = 1, status = status) },
                                        label = { Text(stringResource(label)) },
                                        enabled = !state.writing,
                                    )
                                }
                            }
                        }
                        if (
                            !state.handled && state.items.any {
                                if (state.queue) it.status == "SUBMITTED" else model.canCancel(it)
                            }
                        ) {
                            FilterChip(
                                selecting,
                                {
                                    selecting = !selecting
                                    if (!selecting) model.clearSelection()
                                },
                                label = { Text(stringResource(R.string.ui_select_multiple)) },
                                enabled = !state.writing,
                            )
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
                if (!state.loading && state.error == null && state.items.isEmpty())
                    item {
                        EmptyPanel(
                            stringResource(
                                if (state.queue || state.handled || state.query.isNotBlank() ||
                                    state.status != null || state.period != BookingPeriod.ALL)
                                    R.string.request_empty else R.string.ui_no_personal_bookings
                            )
                        )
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
                                booking.purpose?.takeIf(String::isNotBlank)
                                    ?: booking.resourceName
                                    ?: booking.id,
                                style = MaterialTheme.typography.titleLarge,
                            )
                            SupportingText(booking.code ?: booking.id)
                            BookingStatus(booking.status)
                            OccurrenceLabel(booking)
                            booking.resourceName?.let {
                                InfoLine(stringResource(R.string.nav_rooms), it)
                            }
                            booking.locationName?.let {
                                InfoLine(stringResource(R.string.rooms_location), it)
                            }
                            InfoLine(
                                stringResource(R.string.ui_reservation_time),
                                rangeLabel(booking.startAt, booking.endAt),
                            )
                            booking.participants?.let {
                                InfoLine(
                                    stringResource(R.string.request_participants),
                                    it.toString(),
                                )
                            }
                            val reason = booking.cancellationReason ?: booking.decisionComment
                            reason?.let { InfoLine(stringResource(R.string.request_reason), it) }
                        }
                    }
                    booking.roomOpenedAt?.let { time ->
                        item { InfoLine(stringResource(R.string.open_time), localTime(time)) }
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
                    bookingProgress(state) { decision = it }
                    if (!state.writing && !state.loading)
                        item {
                            ContentSection {
                                if (model.canEdit(booking))
                                    PrimaryAction(stringResource(R.string.reserve_edit)) {
                                        edit(booking)
                                    }
                                TextButton({ changes(booking) }) {
                                    Text(stringResource(R.string.change_history))
                                }
                                if (model.canCancel(booking))
                                    TextButton(
                                        { decision = "CANCEL" },
                                        colors =
                                            ButtonDefaults.textButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                    ) {
                                        Text(stringResource(R.string.request_cancel))
                                    }
                            }
                        }
                }
        }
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
                Button(
                    {
                        decision = null
                        model.applyDecision(action, reason)
                    },
                    enabled =
                        !state.writing &&
                            (reason.trim().length >= 2 || (!required && reason.isBlank())),
                ) {
                    Text(stringResource(R.string.request_confirm))
                }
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
