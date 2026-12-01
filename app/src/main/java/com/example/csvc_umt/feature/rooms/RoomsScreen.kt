package com.example.csvc_umt.feature.rooms

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.rooms.data.*
import java.time.*

@Composable
internal fun RoomsScreen(
    model: RoomsViewModel,
    showBooking: ((String) -> Unit)? = null,
    reserve: (Room, TimeRange?) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val catalogScroll = rememberLazyListState()
    val detailScroll = rememberLazyListState()
    var filterOpen by rememberSaveable { mutableStateOf(!model.policy.hasAny("resource.view")) }
    BackHandler(state.stage != RoomStage.CATALOG, onBack = model::back)

    if (state.stage == RoomStage.CALENDAR) {
        RoomCalendar(state, model, showBooking, reserve)
        return
    }
    val room = state.room
    Column(Modifier.fillMaxSize()) {
        if (state.stage == RoomStage.DETAIL && room != null) {
            val canBook =
                model.policy.hasAny("booking.create") &&
                    (if (state.filter.slot != null) room.isAvailable == true
                    else room.status == "ACTIVE")
            LazyColumn(
                Modifier.weight(1f),
                state = detailScroll,
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { PageHeading(stringResource(R.string.rooms_details), model::back) }
                if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                state.error?.let { error -> item { FailurePanel(error) { model.open(room) } } }
                item { RoomGallery(state, model) }
                item {
                    ContentSection {
                        Text(room.displayName, style = MaterialTheme.typography.headlineSmall)
                        RoomAvailability(room)
                        val location =
                            room.locationName
                                ?: state.locations.find { it.id == room.locationId }?.name
                        listOfNotNull(
                                room.code?.takeIf { it != room.displayName },
                                location,
                                room.typeName,
                            )
                            .takeIf { it.isNotEmpty() }
                            ?.let { Text(it.joinToString(" · ")) }
                        val capacity = state.space?.usableCapacity ?: room.capacity
                        capacity?.let { SupportingText(stringResource(R.string.ui_room_seats, it)) }
                        state.space?.areaSqm?.let {
                            InfoLine(stringResource(R.string.ui_room_area), "$it m²")
                        }
                        room.orgName?.let { InfoLine(stringResource(R.string.ui_managing_org), it) }
                        val operatingStatus = state.space?.operatingStatus ?: room.status
                        operatingStatus?.let {
                            InfoLine(stringResource(R.string.request_status), roomStatus(it))
                        }
                        (state.space?.functionName ?: room.functionName)?.let { Text(it) }
                    }
                }
                if (model.policy.hasAny("calendar.view", "booking.create"))
                    item {
                        OutlinedButton(
                            { model.calendar(room, LocalDate.now(campusZone), CalendarMode.DAY) },
                            Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            UiIcon(R.drawable.ic_calendar)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.rooms_calendar))
                        }
                    }
                if (model.policy.hasAny("resource.view")) {
                    item {
                        SectionHeading(stringResource(R.string.ui_room_closures))
                        if (state.loadingClosures) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (state.closures == null && state.closureError == null) {
                            TextButton({ model.loadClosures() }) {
                                Text(stringResource(R.string.ui_load_closures))
                            }
                        }
                        state.closureError?.let {
                            FailurePanel(it) { model.loadClosures(state.closurePage) }
                        }
                    }
                    val closures = state.closures
                    if (closures != null) {
                        if (closures.items.isEmpty())
                            item { SupportingText(stringResource(R.string.ui_no_closures)) }
                        items(closures.items, key = { "closure-" + it.id }) { closure ->
                            ContentSection {
                                Text(
                                    rangeLabel(closure.startsAt, closure.endsAt),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                SupportingText(
                                    if (closure.status == "PENDING")
                                        stringResource(R.string.status_submitted)
                                    else stringResource(R.string.ui_room_closed)
                                )
                                closure.reason?.takeIf(String::isNotBlank)?.let { Text(it) }
                                HorizontalDivider()
                            }
                        }
                        item {
                            PageControls(
                                state.closurePage,
                                closures.totalPages,
                                !state.loadingClosures,
                                model::loadClosures,
                            )
                        }
                    }
                }
                if (state.assets.isNotEmpty()) {
                    item { SectionHeading(stringResource(R.string.rooms_assets)) }
                    item {
                        ContentSection {
                            for (asset in state.assets) {
                                SupportingText(
                                    listOfNotNull(
                                            asset.title ?: asset.code,
                                            asset.quantity?.let { "× $it" },
                                        )
                                        .joinToString(" · ")
                                )
                            }
                        }
                    }
                }
            }
            if (canBook)
                ActionBar {
                    PrimaryAction(stringResource(R.string.rooms_reserve), icon = R.drawable.ic_booking) {
                        reserve(room, state.filter.slot)
                    }
                }
        } else {
            val searchable = model.policy.hasAny("resource.view", "booking.create")
            val showResults =
                searchable && (model.policy.hasAny("resource.view") || state.filter.slot != null)
            LaunchedEffect(state.page, state.filter) { catalogScroll.scrollToItem(0) }
            LazyColumn(
                Modifier.weight(1f),
                state = catalogScroll,
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    ContentSection {
                        PageHeading(stringResource(R.string.rooms_browse))
                        SupportingText(stringResource(R.string.ui_room_intro))
                    }
                }
                if (searchable)
                    item {
                        PanelCard {
                            if (!filterOpen && model.policy.hasAny("resource.view")) {
                                var quickSearch by rememberSaveable(state.filter.search) {
                                    mutableStateOf(state.filter.search)
                                }
                                SearchControl(
                                    quickSearch,
                                    { if (it.length <= 160) quickSearch = it },
                                    stringResource(R.string.ui_room_search),
                                ) {
                                    model.search(state.filter.copy(search = quickSearch))
                                }
                            }
                            OutlinedButton(
                                { filterOpen = !filterOpen },
                                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Text(
                                    stringResource(
                                        if (filterOpen) R.string.ui_collapse
                                        else R.string.ui_room_filters
                                    )
                                )
                            }
                            state.filter.slot?.let {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    UiIcon(R.drawable.ic_clock)
                                    SupportingText(rangeLabel(it.startAt, it.endAt))
                                }
                            }
                            if (filterOpen) {
                                RoomFilters(model, state) { filter ->
                                    model.search(filter)
                                    filterOpen = false
                                }
                            }
                        }
                    }
                if (model.policy.hasAny("calendar.view")) {
                    item {
                        OutlinedButton(
                            { model.calendar(null) },
                            Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            UiIcon(R.drawable.ic_calendar)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.rooms_calendar))
                        }
                    }
                }
                if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                state.error?.let { error ->
                    item { FailurePanel(error) { model.search(state.filter, state.page) } }
                }
                if (showResults) {
                    item {
                        SectionHeading(
                            stringResource(
                                if (state.filter.slot == null) R.string.ui_room_catalog
                                else R.string.ui_room_results
                            )
                        )
                    }
                    if (!state.loading && state.rooms.isEmpty() && state.error == null)
                        item {
                            EmptyPanel(stringResource(R.string.rooms_empty)) {
                                TextButton({ filterOpen = true }) {
                                    Text(stringResource(R.string.ui_edit_filters))
                                }
                            }
                        }
                    items(state.rooms, key = Room::id) { result ->
                        RoomRow(result, state) { model.open(result) }
                    }
                    item {
                        PageControls(state.page, state.pages, !state.loading) {
                            model.search(state.filter, it)
                        }
                    }
                }
            }
        }
    }
}

internal val Room.displayName
    get() = name?.takeIf(String::isNotBlank) ?: code ?: id

@Composable
private fun RoomRow(room: Room, state: RoomsState, open: () -> Unit) {
    val location = room.locationName ?: state.locations.find { it.id == room.locationId }?.name
    val capacity = room.capacity?.let { stringResource(R.string.ui_room_seats, it) }
    DestinationCard(open) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(R.drawable.ic_rooms)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(room.displayName, style = MaterialTheme.typography.titleMedium)
                val details = listOfNotNull(
                    room.code?.takeIf { it != room.displayName },
                    location,
                    room.typeName,
                )
                if (details.isNotEmpty()) SupportingText(details.joinToString(" · "))
                if (capacity != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UiIcon(R.drawable.ic_people)
                        SupportingText(capacity)
                    }
                }
                RoomAvailability(room)
            }
            UiIcon(R.drawable.ic_arrow)
        }
    }
}

@Composable
private fun roomStatus(status: String): String =
    when (status) {
        "ACTIVE",
        "OPERATING" -> stringResource(R.string.ui_active_status)
        "INACTIVE",
        "CLOSED" -> stringResource(R.string.ui_room_closed)
        "MAINTENANCE" -> stringResource(R.string.ui_room_maintenance)
        else -> status
    }

@Composable
private fun RoomAvailability(room: Room) {
    val available = room.isAvailable ?: return
    val colors = MaterialTheme.colorScheme
    StatusLabel(
        stringResource(if (available) R.string.rooms_free else R.string.rooms_busy),
        if (available) colors.primaryContainer else colors.tertiaryContainer,
        if (available) colors.onPrimaryContainer else colors.onTertiaryContainer,
    )
}

@Composable
private fun RoomFilters(model: RoomsViewModel, state: RoomsState, submit: (RoomFilter) -> Unit) {
    val filter = state.filter
    val canList = model.policy.hasAny("resource.view")
    val canBook = model.policy.hasAny("booking.create")
    val initial =
        filter.slot?.let { Instant.parse(it.startAt).atZone(campusZone) }
            ?: ZonedDateTime.now(campusZone).plusHours(1).withMinute(0).withSecond(0).withNano(0)
    var query by rememberSaveable { mutableStateOf(filter.search) }
    var available by rememberSaveable { mutableStateOf(filter.slot != null || !canList) }
    var date by rememberSaveable { mutableStateOf(initial.toLocalDate().toString()) }
    var start by rememberSaveable { mutableStateOf(initial.toLocalTime().toString()) }
    var end by rememberSaveable {
        mutableStateOf(
            filter.slot
                ?.let { Instant.parse(it.endAt).atZone(campusZone).toLocalTime() }
                ?.toString() ?: initial.toLocalTime().plusHours(1).toString()
        )
    }
    var capacity by rememberSaveable { mutableStateOf(filter.participants?.toString().orEmpty()) }
    var equipment by rememberSaveable { mutableStateOf(filter.equipment) }
    var location by rememberSaveable { mutableStateOf(filter.location) }
    var type by rememberSaveable { mutableStateOf(filter.type) }
    val all = stringResource(R.string.rooms_all)
    val startTime = LocalTime.parse(start)
    val endTime = LocalTime.parse(end)
    val range = rangeOf(LocalDate.parse(date), startTime, endTime)
    val valid =
        !available || (range != null && (capacity.isEmpty() || (capacity.toIntOrNull() ?: 0) > 0))
    val search = {
        if (valid && (canList || canBook))
            submit(
                RoomFilter(
                    query,
                    location,
                    type,
                    if (available) range else null,
                    capacity.toIntOrNull(),
                    equipment,
                )
            )
    }
    if (canBook && canList) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.rooms_find_free), Modifier.weight(1f))
            Switch(available, { available = it })
        }
    }
    if (canList || canBook)
        SearchControl(
            query,
            { if (it.length <= 160) query = it },
            stringResource(R.string.ui_room_search),
            search,
        )
    if (state.locations.isNotEmpty()) {
        val current = state.locations.find { it.id == location }
        val ids = remember(state.locations) { state.locations.mapTo(hashSetOf(), Lookup::id) }
        val parentLabel = stringResource(R.string.ui_up_one_level)
        val children =
            state.locations.filter {
                if (current == null) it.parentId !in ids else it.parentId == current.id
            }
        ChoiceMenu(
            stringResource(R.string.rooms_location) + " · " + (current?.name ?: all),
            listOf(null) + children,
            { it?.name ?: if (current == null) all else parentLabel },
        ) {
            location = it?.id ?: current?.parentId?.takeIf { parent -> parent in ids }
        }
    }
    if (state.types.isNotEmpty()) {
        ChoiceMenu(
            stringResource(R.string.rooms_type) +
                " · " +
                (state.types.find { it.id == type }?.name ?: all),
            listOf(null) + state.types,
            { it?.name ?: all },
        ) {
            type = it?.id
        }
    }
    state.lookupError?.let { FailurePanel(it, model::loadLookups) }
    if (available && canBook) {
        DateControl(R.string.rooms_date, LocalDate.parse(date)) { date = it.toString() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeControl(R.string.rooms_start, startTime) { start = it.toString() }
            TimeControl(R.string.rooms_end, endTime) { end = it.toString() }
        }
        if (range == null)
            Text(
                stringResource(R.string.rooms_invalid_time),
                color = MaterialTheme.colorScheme.error,
            )
        OutlinedTextField(
            capacity,
            { if (it.length <= 8 && it.all(Char::isDigit)) capacity = it },
            Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            label = { Text(stringResource(R.string.rooms_size)) },
        )
        OutlinedTextField(
            equipment,
            { if (it.length <= 100) equipment = it },
            Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.rooms_equipment)) },
        )
    }
    if (canList || canBook)
        PrimaryAction(stringResource(R.string.request_search_button), valid, action = search)
}
