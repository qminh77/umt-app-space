package com.example.csvc_umt.feature.changes

import com.microsoft.fluentui.tokenized.controls.Button as FluentButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.changes.data.*
import com.example.csvc_umt.feature.requests.BookingStatus
import com.example.csvc_umt.feature.requests.localTime
import com.example.csvc_umt.feature.reservation.*
import com.example.csvc_umt.feature.reservation.data.Option
import com.example.csvc_umt.feature.rooms.campusZone
import com.example.csvc_umt.feature.rooms.data.Room
import com.example.csvc_umt.feature.rooms.displayName
import com.example.csvc_umt.feature.rooms.rangeLabel
import java.time.*
import kotlinx.serialization.json.*

@Composable
internal fun ChangeScreen(model: ChangeViewModel, close: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf(false) }
    val request = state.selected
    val back = {
        if (!state.writing) {
            if (edit) edit = false else if (request != null) model.reload() else close()
        }
    }
    BackHandler(onBack = back)
    LaunchedEffect(state.submitted) { if (state.submitted) edit = false }
    LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            BackAction(back, enabled = !state.writing)
            if (state.busy || state.writing) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { error ->
                FailurePanel(error) {
                    edit = false
                    model.reload()
                }
            }
            if (state.submitted)
                ContentSection { SupportingText(stringResource(R.string.change_sent)) }
        }
        item {
            ContentSection {
                BookingStatus(state.booking.status)
                Text(
                    state.booking.resourceName ?: state.booking.code ?: state.booking.id,
                    style = MaterialTheme.typography.titleMedium,
                )
                SupportingText(rangeLabel(state.booking.startAt, state.booking.endAt))
            }
        }
        if (edit)
            item { key(request?.id, state.booking.version) { ChangeEditor(model, state, request) } }
        else if (request == null) {
            if (state.canEditTarget && state.booking.status == "APPROVED")
                item { PrimaryAction(stringResource(R.string.change_amend)) { edit = true } }
            items(state.rows, key = ChangeRequest::id) { row ->
                ListRow({ model.select(row) }) {
                    Text(
                        stringResource(changeLabel(row.operation)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    SupportingText(row.code)
                    Text(row.reason, style = MaterialTheme.typography.bodyMedium)
                    BookingStatus(row.status)
                }
            }
            if (state.rows.isEmpty() && !state.busy && state.error == null)
                item { EmptyPanel(stringResource(R.string.request_empty)) }
        } else
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ContentSection {
                        BookingStatus(request.status)
                        Text(
                            stringResource(changeLabel(request.operation)),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(request.code, style = MaterialTheme.typography.labelMedium)
                        Text(request.reason)
                    }
                    state.context?.before?.let { before ->
                        ContentSection {
                            SectionHeading(stringResource(R.string.change_before))
                            before.resourceName?.let {
                                InfoLine(stringResource(R.string.nav_rooms), it)
                            }
                            before.startAt?.let {
                                InfoLine(stringResource(R.string.rooms_start), localTime(it))
                            }
                            before.endAt?.let {
                                InfoLine(stringResource(R.string.rooms_end), localTime(it))
                            }
                            before.participants?.let {
                                InfoLine(
                                    stringResource(R.string.request_participants),
                                    it.toString(),
                                )
                            }
                            before.purpose?.let {
                                InfoLine(stringResource(R.string.request_purpose), it)
                            }
                        }
                    }
                    ContentSection {
                        SectionHeading(stringResource(R.string.change_after))
                        val payload = request.payload
                        val segments = payload?.get("segments") as? JsonArray
                        for (segment in segments.orEmpty().filterIsInstance<JsonObject>()) {
                            val start = (segment["startAt"] as? JsonPrimitive)?.contentOrNull
                            val end = (segment["endAt"] as? JsonPrimitive)?.contentOrNull
                            if (start != null && end != null) SupportingText(rangeLabel(start, end))
                        }
                        val replacements = payload?.get("replacements") as? JsonArray
                        val unnamed = stringResource(R.string.rooms_unnamed)
                        for (replacement in replacements.orEmpty().filterIsInstance<JsonObject>()) {
                            val from =
                                (replacement["fromResourceId"] as? JsonPrimitive)?.contentOrNull
                            val to = (replacement["toResourceId"] as? JsonPrimitive)?.contentOrNull
                            val names =
                                listOfNotNull(from, to).map { id ->
                                    if (id == state.booking.resourceId)
                                        state.booking.resourceName ?: unnamed
                                    else state.options.find { it.id == id }?.displayName(unnamed) ?: unnamed
                                }
                            SupportingText(names.joinToString(" → "))
                        }
                        if (request.operation == "EMERGENCY_CANCEL")
                            Text(stringResource(R.string.change_emergency))
                        request.proposedResourceName?.let {
                            InfoLine(stringResource(R.string.nav_rooms), it)
                        }
                        request.proposedStartAt?.let {
                            InfoLine(stringResource(R.string.rooms_start), localTime(it))
                        }
                        request.proposedEndAt?.let {
                            InfoLine(stringResource(R.string.rooms_end), localTime(it))
                        }
                        request.proposedParticipants?.let {
                            InfoLine(stringResource(R.string.request_participants), it.toString())
                        }
                        request.proposedPurpose?.let {
                            InfoLine(stringResource(R.string.request_purpose), it)
                        }
                    }
                    val context = state.context
                    context?.unavailableReason?.let { Text(it) }
                    if (
                        state.canEditTarget &&
                            request.requestedBy == model.userId &&
                            request.operation == null &&
                            request.status == "CHANGES_REQUESTED"
                    )
                        FluentButton(onClick = { edit = true }, text = stringResource(R.string.change_edit))
                    if (model.policy.hasAny("booking.approve") && context != null)
                        for (task in context.decisionTasks) key(task.taskId) {
                            val step = context.workflow?.tasks?.find { it.taskId == task.taskId }
                            if (step != null)
                                ContentSection {
                                    Text(
                                        task.stepName,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    var comment by remember { mutableStateOf("") }
                                    var confirm by remember { mutableStateOf<String?>(null) }
                                    OutlinedTextField(
                                        comment,
                                        { if (it.length <= 500) comment = it },
                                        label = { Text(stringResource(R.string.request_reason)) },
                                    )
                                    for ((action, label) in
                                        listOf(
                                            "APPROVE" to R.string.request_approve,
                                            "REJECT" to R.string.request_reject,
                                            "REQUEST_CHANGES" to R.string.request_return,
                                        )) {
                                        if (action != "REQUEST_CHANGES" || step.allowRequestChanges)
                                            TextButton(
                                                { confirm = action },
                                                enabled =
                                                    !state.writing &&
                                                        (comment.trim().length >= 2 ||
                                                            (comment.isBlank() &&
                                                                action == "APPROVE" &&
                                                                !task.override)),
                                            ) {
                                                Text(stringResource(label))
                                            }
                                    }
                                    confirm?.let { action ->
                                        AlertDialog(
                                            onDismissRequest = { confirm = null },
                                            title = { Text(request.code) },
                                            text = {
                                                Text(
                                                    task.stepName +
                                                        " · " +
                                                        stringResource(
                                                            when (action) {
                                                                "APPROVE" ->
                                                                    R.string.request_approve
                                                                "REJECT" -> R.string.request_reject
                                                                else -> R.string.request_return
                                                            }
                                                        )
                                                )
                                            },
                                            confirmButton = {
                                                FluentButton(
                                                    text = stringResource(R.string.request_confirm),
                                                    onClick = {
                                                        confirm = null
                                                        model.decide(task, action, comment)
                                                    },
                                                )
                                            },
                                            dismissButton = {
                                                TextButton({ confirm = null }) {
                                                    Text(stringResource(R.string.request_dismiss))
                                                }
                                            },
                                        )
                                    }
                                }
                        }
                }
            }
    }
}

private fun changeLabel(operation: String?) =
    when (operation) {
        "EMERGENCY_CANCEL" -> R.string.change_emergency
        "REPLACE_RESOURCE" -> R.string.change_replace
        "SPLIT" -> R.string.change_split
        else -> R.string.change_amend
    }

@Composable
private fun ChangeEditor(model: ChangeViewModel, state: ChangeState, previous: ChangeRequest?) {
    var pending by remember { mutableStateOf<JsonObject?>(null) }
    val booking = state.booking
    val unnamed = stringResource(R.string.rooms_unnamed)
    val oldStart = Instant.parse(previous?.proposedStartAt ?: booking.startAt).atZone(campusZone)
    val oldEnd = Instant.parse(previous?.proposedEndAt ?: booking.endAt).atZone(campusZone)
    var start by remember { mutableStateOf(oldStart) }
    var end by remember { mutableStateOf(oldEnd) }
    var split by remember {
        mutableStateOf(oldStart.plusMinutes(Duration.between(oldStart, oldEnd).toMinutes() / 2))
    }
    var answers by remember {
        mutableStateOf(previous?.proposedFormData ?: booking.formData ?: JsonObject(emptyMap()))
    }
    var operation by remember { mutableStateOf("AMEND") }
    var reason by remember { mutableStateOf(previous?.reason.orEmpty()) }
    var purpose by remember {
        mutableStateOf(previous?.proposedPurpose ?: booking.purpose.orEmpty())
    }
    var people by remember {
        mutableStateOf(
            (previous?.proposedParticipants ?: booking.participants)?.toString().orEmpty()
        )
    }
    var room by remember { mutableStateOf(previous?.proposedResourceId ?: booking.resourceId) }
    val roomLabel = state.options.find { it.id == room }?.displayName(unnamed)
        ?: booking.resourceName?.takeIf { room == booking.resourceId && it.isNotBlank() }
        ?: unnamed
    var query by remember { mutableStateOf("") }
    val modes =
        listOf("AMEND", "EMERGENCY_CANCEL", "REPLACE_RESOURCE", "SPLIT").associateWith {
            stringResource(changeLabel(it))
        }
    ContentSection {
        if (previous == null)
            ChoiceMenu(modes.getValue(operation), modes.keys.toList(), modes::getValue) {
                operation = it
            }
        if (operation == "REPLACE_RESOURCE" || operation == "AMEND") {
            OutlinedTextField(
                query,
                { if (it.length <= 120) query = it },
                label = { Text(stringResource(R.string.rooms_browse)) },
            )
            TextButton({ model.options(query) }) {
                Text(stringResource(R.string.request_search_button))
            }
            val choices =
                if (operation == "REPLACE_RESOURCE")
                    state.options.filter { it.id != booking.resourceId }
                else state.options
            ChoiceMenu(
                stringResource(R.string.change_options) +
                    " · " +
                    roomLabel,
                choices,
                { r: Room -> r.displayName(unnamed) },
            ) {
                room = it.id
            }
        }
        if (operation == "AMEND") {
            LaunchedEffect(booking.id) { model.loadForm() }
            val form = state.purpose
            if (form != null) {
                val selectedRoom = state.options.find { it.id == room }
                val pickers =
                    mapOf(
                        "PICKER_RESOURCE" to
                            listOf(
                                Option(room, roomLabel)
                            ),
                        "PICKER_LOCATION" to
                            listOfNotNull(
                                selectedRoom?.locationId?.let {
                                    Option(it, selectedRoom.locationName ?: it)
                                }
                            ),
                        "PICKER_USER" to listOf(Option(model.userId, model.userId)),
                    )
                FormFields(form.fields, answers, pickers, model::upload) { answers = it }
            }
            DateControl(R.string.rooms_start, start.toLocalDate()) {
                start = it.atTime(start.toLocalTime()).atZone(campusZone)
            }
            TimeControl(R.string.rooms_start, start.toLocalTime()) {
                start = start.toLocalDate().atTime(it).atZone(campusZone)
            }
            DateControl(R.string.rooms_end, end.toLocalDate()) {
                end = it.atTime(end.toLocalTime()).atZone(campusZone)
            }
            TimeControl(R.string.rooms_end, end.toLocalTime()) {
                end = end.toLocalDate().atTime(it).atZone(campusZone)
            }
            OutlinedTextField(
                purpose,
                { if (it.length <= 500) purpose = it },
                label = { Text(stringResource(R.string.request_purpose)) },
            )
            OutlinedTextField(
                people,
                { if (it.length <= 9 && it.all(Char::isDigit)) people = it },
                label = { Text(stringResource(R.string.request_participants)) },
            )
        }
        if (operation == "SPLIT") {
            Text(localTime(booking.startAt) + " – " + localTime(booking.endAt))
            DateControl(R.string.change_split_at, split.toLocalDate()) {
                split = it.atTime(split.toLocalTime()).atZone(campusZone)
            }
            TimeControl(R.string.change_split_at, split.toLocalTime()) {
                split = split.toLocalDate().atTime(it).atZone(campusZone)
            }
        }
        OutlinedTextField(
            reason,
            { if (it.length <= 2000) reason = it },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.change_reason)) },
        )
    }
    val valid =
        when (operation) {
            "REPLACE_RESOURCE" -> room != booking.resourceId
            "SPLIT" -> split > oldStart && split < oldEnd
            "AMEND" ->
                state.purpose?.let { validFields(it.fields, answers) } == true &&
                    end > start &&
                    (people.toIntOrNull() ?: 0) > 0 &&
                    (purpose.isBlank() || purpose.trim().length >= 2)
            else -> true
        }
    PrimaryAction(
        title = stringResource(R.string.ui_change_review),
        action = {
            val body = buildJsonObject {
                put("reason", reason.trim())
                if (operation != "AMEND") put("operation", operation)
                when (operation) {
                    "AMEND" -> {
                        put("startAt", start.toInstant().toString())
                        put("endAt", end.toInstant().toString())
                        put("resourceId", room)
                        put("participants", people.toInt())
                        if (purpose.isNotBlank()) put("purpose", purpose.trim())
                        val fields = state.purpose?.fields.orEmpty()
                        if (fields.isNotEmpty()) put("formData", editableValues(fields, answers))
                    }
                    "REPLACE_RESOURCE" ->
                        putJsonArray("replacements") {
                            addJsonObject {
                                put("fromResourceId", booking.resourceId)
                                put("toResourceId", room)
                            }
                        }
                    "SPLIT" ->
                        putJsonArray("segments") {
                            addJsonObject {
                                put("startAt", booking.startAt)
                                put("endAt", split.toInstant().toString())
                            }
                            addJsonObject {
                                put("startAt", split.toInstant().toString())
                                put("endAt", booking.endAt)
                            }
                        }
                }
            }
            pending = body
        },
        enabled =
            valid &&
                state.uploads == 0 &&
                reason.trim().length >= 2 &&
                !state.writing &&
                state.canEditTarget,
    )
    pending?.let { body ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.ui_change_review)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(modes.getValue(operation), style = MaterialTheme.typography.titleMedium)
                    if (operation == "AMEND") {
                        SupportingText(
                            rangeLabel(start.toInstant().toString(), end.toInstant().toString())
                        )
                        InfoLine(stringResource(R.string.request_participants), people)
                    }
                    if (operation == "REPLACE_RESOURCE" || operation == "AMEND") {
                        InfoLine(stringResource(R.string.nav_rooms), roomLabel)
                    }
                    if (operation == "SPLIT") {
                        InfoLine(
                            stringResource(R.string.change_split_at),
                            localTime(split.toInstant().toString()),
                        )
                    }
                    InfoLine(stringResource(R.string.change_reason), reason.trim())
                }
            },
            confirmButton = {
                FluentButton(
                    text = stringResource(R.string.reserve_send),
                    onClick = {
                        pending = null
                        model.send(body, previous)
                    },
                    enabled = !state.writing,
                )
            },
            dismissButton = {
                TextButton({ pending = null }) { Text(stringResource(R.string.ui_edit_request)) }
            },
        )
    }
}
