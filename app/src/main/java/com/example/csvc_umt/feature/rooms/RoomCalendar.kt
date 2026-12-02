package com.example.csvc_umt.feature.rooms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.rooms.data.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.TemporalAdjusters

@Composable
internal fun RoomCalendar(
    state: RoomsState,
    model: RoomsViewModel,
    showBooking: ((String) -> Unit)?,
    reserve: (Room, TimeRange?) -> Unit,
) {
    var selectedEvent by remember(state.date, state.mode) { mutableStateOf<CalendarEvent?>(null) }
    val canView = model.policy.hasAny("calendar.view")
    var filtersOpen by remember { mutableStateOf(false) }
    LaunchedEffect(filtersOpen) { if (filtersOpen) model.loadCalendarTypes() }
    val today = LocalDate.now(campusZone)
    val events =
        remember(state.events, state.date, state.mode) {
            val byDay = state.events.groupBy { campusDay(it.startAt) }
            if (state.mode == CalendarMode.MONTH) {
                val startOfDay = state.date.atStartOfDay(campusZone).toInstant()
                val endOfDay = state.date.plusDays(1).atStartOfDay(campusZone).toInstant()
                val dayEvents =
                    state.events.filter {
                        Instant.parse(it.startAt) < endOfDay && Instant.parse(it.endAt) > startOfDay
                    }
                mapOf(state.date to dayEvents).filterValues { it.isNotEmpty() }
            } else byDay.toSortedMap()
        }
    LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeading(stringResource(R.string.rooms_calendar), model::back) }
        state.room?.let { room -> item { SupportingText(room.displayName) } }
        item {
            PanelCard {
                if (canView) {
                    val labels =
                        listOf(
                            R.string.rooms_day,
                            R.string.rooms_week,
                            R.string.rooms_month,
                            R.string.rooms_agenda,
                        )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        CalendarMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                mode == state.mode,
                                { model.calendar(state.room, state.date, mode) },
                                shape = SegmentedButtonDefaults.itemShape(index, 4),
                                icon = {},
                                label = {
                                    Text(
                                        stringResource(labels[index]),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                            )
                        }
                    }
                }
                if (canView) {
                    TextButton({ filtersOpen = !filtersOpen }) {
                        Text(
                            stringResource(
                                if (filtersOpen) R.string.ui_collapse
                                else R.string.ui_calendar_filters
                            )
                        )
                    }
                    if (filtersOpen) CalendarFilters(state, model)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton({
                        model.calendar(state.room, moveDate(state.date, state.mode, -1))
                    }) {
                        UiIcon(R.drawable.ic_back, stringResource(R.string.request_previous))
                    }
                    DateControl(R.string.rooms_date, state.date, Modifier.weight(1f)) { model.calendar(state.room, it) }
                    IconButton({
                        model.calendar(state.room, moveDate(state.date, state.mode, 1))
                    }) {
                        UiIcon(R.drawable.ic_arrow, stringResource(R.string.request_next))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ model.calendar(state.room, today) }) {
                        Text(stringResource(R.string.rooms_today))
                    }
                    if (
                        state.room != null &&
                            state.mode != CalendarMode.DAY &&
                            model.policy.hasAny("booking.create")
                    ) {
                        TextButton({ model.calendar(state.room, state.date, CalendarMode.DAY) }) {
                            Text(stringResource(R.string.rooms_slots))
                        }
                    }
                }
                if (state.mode == CalendarMode.WEEK || state.mode == CalendarMode.MONTH) {
                    DateGrid(state) { day ->
                        model.calendar(
                            state.room,
                            day,
                            if (state.mode == CalendarMode.WEEK) CalendarMode.DAY else state.mode,
                        )
                    }
                }
            }
        }
        if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        state.error?.let { error -> item { FailurePanel(error) { model.calendar(state.room) } } }
        for ((date, rows) in events) {
            item(key = "date-$date") { SectionHeading(formattedDate(date)) }
            items(rows, key = CalendarEvent::id) { event ->
                DestinationCard({ selectedEvent = event }) {
                    Text(
                        event.title?.takeIf(String::isNotBlank)
                            ?: stringResource(R.string.rooms_busy),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    SupportingText(rangeLabel(event.startAt, event.endAt))
                    event.resourceName
                        ?.takeUnless { it == state.room?.displayName }
                        ?.let { SupportingText(it) }
                }
            }
        }
        if (state.cursor != null)
            item {
                TextButton({ model.calendar(state.room, more = true) }) {
                    Text(stringResource(R.string.rooms_more))
                }
            }
        if (state.slots.isNotEmpty()) item { SectionHeading(stringResource(R.string.rooms_slots)) }
        items(state.slots, key = Slot::startAt) { slot ->
            val free = slot.status == "FREE"
            val colors = MaterialTheme.colorScheme
            val label =
                slot.eventTitle?.takeIf(String::isNotBlank)
                    ?: stringResource(if (free) R.string.rooms_free else R.string.rooms_busy)
            PanelCard {
                Text(
                    rangeLabel(slot.startAt, slot.endAt),
                    style = MaterialTheme.typography.titleMedium,
                )
                StatusLabel(
                    label,
                    if (free) colors.primaryContainer else colors.surfaceVariant,
                    if (free) colors.onPrimaryContainer else colors.onSurfaceVariant,
                )
                if (
                    free &&
                    model.policy.hasAny("booking.create") &&
                    Instant.parse(slot.startAt) > Instant.now()
                ) {
                    state.room?.let { room ->
                        PrimaryAction(stringResource(R.string.ui_book_slot)) {
                            reserve(room, TimeRange(slot.startAt, slot.endAt))
                        }
                    }
                }
            }
        }
        if (!state.loading && state.error == null && events.isEmpty() && state.slots.isEmpty())
            item { EmptyPanel(stringResource(R.string.ui_no_schedule)) }
    }
    selectedEvent?.let { event ->
        AlertDialog(
            { selectedEvent = null },
            title = { Text(event.title ?: stringResource(R.string.rooms_busy)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SupportingText(rangeLabel(event.startAt, event.endAt))
                    event.resourceName?.let { SupportingText(it) }
                    event.description?.takeIf(String::isNotBlank)?.let { Text(it) }
                    event.typeName?.let { InfoLine(stringResource(R.string.ui_event_type), it) }
                    event.status?.let {
                        InfoLine(stringResource(R.string.request_status), eventStatus(it))
                    }
                    if (showBooking != null && event.bookingId != null) {
                        TextButton({
                            selectedEvent = null
                            showBooking(requireNotNull(event.bookingId))
                        }) {
                            Text(stringResource(R.string.ui_view_booking))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton({ selectedEvent = null }) {
                    Text(stringResource(R.string.request_dismiss))
                }
            },
        )
    }
}

@Composable
private fun CalendarFilters(state: RoomsState, model: RoomsViewModel) {
    val filter = state.calendarFilter
    val all = stringResource(R.string.rooms_all)
    fun update(value: CalendarFilter) {
        model.calendar(state.room, filter = value)
    }
    if (state.room == null && state.rooms.isNotEmpty()) {
        ChoiceMenu(
            stringResource(R.string.nav_rooms) + " · " + (filter.room?.displayName ?: all),
            listOf(null) + state.rooms,
            { it?.displayName ?: all },
        ) {
            update(filter.copy(room = it, locationId = if (it == null) filter.locationId else null))
        }
    }
    if (state.room == null && filter.room == null && state.locations.isNotEmpty()) {
        val location = state.locations.find { it.id == filter.locationId }
        ChoiceMenu(
            stringResource(R.string.rooms_location) + " · " + (location?.name ?: all),
            listOf(null) + state.locations,
            { it?.name ?: all },
        ) {
            update(filter.copy(locationId = it?.id))
        }
    }
    if (state.eventTypes.isNotEmpty()) {
        val type = state.eventTypes.find { it.id == filter.typeId }
        ChoiceMenu(
            stringResource(R.string.ui_event_type) + " · " + (type?.name ?: all),
            listOf(null) + state.eventTypes,
            { it?.name ?: all },
        ) {
            update(filter.copy(typeId = it?.id))
        }
    }
    val statuses = listOf("ACTIVE", "CANCELLED", "COMPLETED").associateWith { eventStatus(it) }
    ChoiceMenu(
        stringResource(R.string.request_status) + " · " + (statuses[filter.status] ?: all),
        listOf(null) + statuses.keys,
        { statuses[it] ?: all },
    ) {
        update(filter.copy(status = it))
    }
}

@Composable
private fun eventStatus(status: String): String =
    when (status) {
        "ACTIVE" -> stringResource(R.string.ui_active_status)
        "CANCELLED" -> stringResource(R.string.status_cancelled)
        "COMPLETED" -> stringResource(R.string.status_completed)
        else -> status
    }

@Composable
private fun DateGrid(state: RoomsState, select: (LocalDate) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val month = state.mode == CalendarMode.MONTH
    val first = if (month) state.date.withDayOfMonth(1) else state.date
    val monday = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val count = if (month) (first.lengthOfMonth() + first.dayOfWeek.value + 5) / 7 else 1
    val active =
        remember(state.events) { state.events.mapTo(hashSetOf()) { campusDay(it.startAt) } }
    Row(Modifier.fillMaxWidth()) {
        for (day in DayOfWeek.values()) {
            Text(
                day.getDisplayName(java.time.format.TextStyle.NARROW, locale),
                Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
    repeat(count) { week ->
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { offset ->
                val date = monday.plusDays((week * 7 + offset).toLong())
                if (month && date.month != first.month) Spacer(Modifier.weight(1f))
                else {
                    val label = formattedDate(date)
                    val isSelected = date == state.date
                    Surface(
                        onClick = { select(date) },
                        modifier =
                            Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                                contentDescription = label
                            },
                        color =
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface,
                        contentColor =
                            if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                date.dayOfMonth.toString() + if (date in active) "•" else "",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun moveDate(date: LocalDate, mode: CalendarMode, delta: Long): LocalDate =
    when (mode) {
        CalendarMode.DAY -> date.plusDays(delta)
        CalendarMode.WEEK,
        CalendarMode.AGENDA -> date.plusWeeks(delta)
        CalendarMode.MONTH -> date.plusMonths(delta)
    }

@Composable
private fun formattedDate(date: LocalDate): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
        .withLocale(LocalConfiguration.current.locales[0])
        .format(date)

private fun campusDay(iso: String) = Instant.parse(iso).atZone(campusZone).toLocalDate()

internal fun rangeLabel(start: String, end: String): String {
    val from = Instant.parse(start).atZone(campusZone)
    val to = Instant.parse(end).atZone(campusZone)
    val dateAndTime = DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")
    val time = DateTimeFormatter.ofPattern("HH:mm")
    return dateAndTime.format(from) +
        " – " +
        if (from.toLocalDate() == to.toLocalDate()) time.format(to) else dateAndTime.format(to)
}
