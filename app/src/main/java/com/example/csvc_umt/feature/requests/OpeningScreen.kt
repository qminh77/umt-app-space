package com.example.csvc_umt.feature.requests

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.requests.data.*
import com.example.csvc_umt.feature.rooms.rangeLabel
import com.microsoft.fluentui.tokenized.controls.CheckBox

@Composable
internal fun OpeningScreen(state: OpeningState, model: OpeningViewModel, showBooking: (String) -> Unit) {
    val canGoBack = !model.standalone || state.target != null || state.opened != null
    BackHandler(enabled = canGoBack) { model.back() }
    val review = state.review
    var checked by remember(review) { mutableStateOf(emptySet<String>()) }
    var note by remember(review) { mutableStateOf("") }
    var confirming by remember(review) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canGoBack) IconButton(onClick = model::back, enabled = !state.writing) {
                        UiIcon(R.drawable.ic_back, stringResource(R.string.request_back))
                    }
                    Text(
                        stringResource(if (state.target == null) R.string.open_queue else R.string.open_room),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
            }
            state.error?.let { item { FailurePanel(it, model::reload) } }
            val opened = state.opened
            when {
                opened != null -> item {
                    ContentSection {
                        SectionHeading(stringResource(R.string.open_success))
                        SupportingText(opened.resourceName ?: opened.code.orEmpty())
                        PrimaryAction(stringResource(R.string.ui_view_booking)) {
                            model.back()
                            showBooking(opened.id)
                        }
                    }
                }
                state.target == null -> {
                    if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if (!state.loading && state.slots.isEmpty() && state.error == null)
                        item { SupportingText(stringResource(R.string.open_none)) }
                    items(state.slots, key = { it.booking.id }) { slot ->
                        val b = slot.booking
                        ListRow({ model.select(slot) }) {
                            SectionHeading(b.resourceName ?: b.code.orEmpty())
                            SupportingText(listOfNotNull(b.locationName, b.code).joinToString(" · "))
                            Text(rangeLabel(b.startAt, b.endAt), style = MaterialTheme.typography.bodyMedium)
                            b.purpose?.let { SupportingText(it) }
                        }
                    }
                }
                review == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                else -> {
                    val b = review.opening.booking
                    item {
                        ContentSection {
                            SectionHeading(b.resourceName ?: b.code.orEmpty())
                            SupportingText(listOfNotNull(b.locationName, b.code).joinToString(" · "))
                            b.requesterName?.let { InfoLine(stringResource(R.string.open_requester), it) }
                            b.purpose?.let { InfoLine(stringResource(R.string.open_purpose), it) }
                            InfoLine(stringResource(R.string.ui_reservation_time), rangeLabel(b.startAt, b.endAt))
                            InfoLine(stringResource(R.string.open_from), localTime(review.opening.from.toString()))
                        }
                    }
                    if (review.items.isNotEmpty()) {
                        item {
                            SectionHeading(stringResource(R.string.open_assets))
                            SupportingText(stringResource(R.string.open_check_assets))
                        }
                        items(review.items, key = { it.id }) { asset ->
                            val label = stringResource(R.string.open_item, asset.title, asset.code, asset.quantity)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CheckBox(
                                    checked = asset.id in checked,
                                    enabled = !state.writing,
                                    modifier = Modifier.semantics { contentDescription = label },
                                    onCheckedChanged = { selected ->
                                        checked = if (selected) checked + asset.id else checked - asset.id
                                    },
                                )
                                Text(label, Modifier.weight(1f).padding(start = 12.dp))
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            note, { if (it.length <= 500) note = it }, Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.open_note)) },
                            enabled = !state.writing, minLines = 2, maxLines = 5,
                            supportingText = { Text(stringResource(R.string.open_length, note.length)) },
                        )
                    }
                }
            }
        }
        if (review != null) {
            ActionBar {
                if (state.writing) LinearProgressIndicator(Modifier.fillMaxWidth())
                PrimaryAction(stringResource(R.string.open_confirm),
                    !state.writing && review.items.all { it.id in checked }) { confirming = true }
            }
        }
    }
    if (confirming && review != null && !state.writing) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.open_confirm)) },
            text = {
                Text(stringResource(R.string.open_question,
                    review.opening.booking.resourceName ?: review.opening.booking.code.orEmpty()))
            },
            confirmButton = {
                TextButton({
                    confirming = false
                    model.confirm(review, checked, note)
                }) { Text(stringResource(R.string.open_accept)) }
            },
            dismissButton = {
                TextButton({ confirming = false }) { Text(stringResource(R.string.request_dismiss)) }
            },
        )
    }
}
