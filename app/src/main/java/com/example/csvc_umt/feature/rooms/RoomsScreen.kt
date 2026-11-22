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
                if (model.policy.hasAny("calendar.view", "booking.create"))
                    item {
                        TextButton(
                            { model.calendar(room, LocalDate.now(campusZone), CalendarMode.DAY) },
                            Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.rooms_calendar))
                        }
                    }
            }
            if (canBook)
                ActionBar {
                    PrimaryAction(stringResource(R.string.rooms_reserve)) {
