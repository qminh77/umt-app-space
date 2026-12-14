package com.example.csvc_umt.feature.reservation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.account.data.AccountProfile
import com.example.csvc_umt.feature.reservation.data.*
import com.example.csvc_umt.feature.rooms.campusZone
import com.example.csvc_umt.feature.rooms.data.*
import com.example.csvc_umt.feature.rooms.displayName
import com.example.csvc_umt.feature.rooms.rangeLabel
import java.time.*
import kotlinx.serialization.json.*

@Composable
internal fun ReservationScreen(
    model: ReservationViewModel,
    user: AccountProfile,
    openReceipt: ((String) -> Unit)? = null,
    close: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val d = model.draft
    val locale = if (LocalConfiguration.current.locales[0].language == "en") "en-US" else "vi-VN"
    val start = d.date.atTime(d.start).atZone(campusZone).toInstant()
    val end = d.endDate.atTime(d.end).atZone(campusZone).toInstant()
    val range = TimeRange(start.toString(), end.toString())
    val purpose = state.purposes.find { it.key == d.purposeKey } ?: state.purposes.firstOrNull()
    LaunchedEffect(purpose?.key) {
        if (model.editing == null && purpose?.settings?.requireOrg == true) model.organizations()
    }
    val back = {
        if (!state.busy) {
            if (d.review && state.receipt == null) d.review = false else close()
        }
    }
    BackHandler(onBack = back)
    val receipt = state.receipt
    val scroll = rememberScrollState()
    LaunchedEffect(d.review, receipt?.id) { scroll.scrollTo(0) }
    val validRange = end > start && start > Instant.now()
    val people = d.participants.toIntOrNull() ?: 0
    val capacity = listOfNotNull(purpose?.settings?.maxParticipants, d.room.capacity).minOrNull()
    val validPeople = people > 0 && (capacity == null || people <= capacity)
    val validPurpose =
        d.detail.trim().length >= 2 ||
            (d.detail.isBlank() && purpose?.settings?.requirePurposeDetail == false)
    val validOrg = purpose?.settings?.requireOrg != true || model.editing != null || d.orgId != null
    val validRecurrence =
        d.frequency == null ||
            ((d.interval.toIntOrNull() ?: 0) in 1..104 &&
                (d.until?.let { it >= d.date } ?: true) &&
                ((d.count.isBlank() && d.until != null) ||
                    (d.count.toIntOrNull() ?: 0) in
                        1..minOf(104, purpose?.settings?.maxRecurrenceOccurrences ?: 0)))
    val title =
        when {
            receipt != null -> R.string.ui_receipt_title
            d.review -> R.string.reserve_review
            model.editing == null -> R.string.reserve_create
            else -> R.string.reserve_edit
        }
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PageHeading(stringResource(title), if (state.busy) null else back)
            if (receipt == null && purpose != null) {
                Text(
                    stringResource(
                        if (d.review) R.string.ui_step_review else R.string.ui_step_edit
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                LinearProgressIndicator(
                    progress = { if (d.review) 1f else .5f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { FailurePanel(it) }
            state.policyError?.let {
                Text(
                    stringResource(R.string.reserve_policy, it),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (receipt != null) {
                PanelCard {
                    IconTile(R.drawable.ic_check)
                    Text(
                        stringResource(R.string.reserve_done, receipt.code ?: receipt.id),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    SupportingText(d.room.displayName)
                    SupportingText(rangeLabel(range.startAt, range.endAt))
                    if (receipt.occurrenceCount > 1)
                        Text(stringResource(R.string.reserve_count, receipt.occurrenceCount))
                }
            } else if (purpose == null) {
                if (!state.busy)
                    EmptyPanel(stringResource(R.string.reserve_empty_purpose)) {
                        TextButton(model::load) { Text(stringResource(R.string.retry)) }
                    }
            } else {
                PanelCard {
                    IconTile(R.drawable.ic_rooms)
                    Text(d.room.displayName, style = MaterialTheme.typography.titleLarge)
                    d.room.locationName?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (d.review) SupportingText(rangeLabel(range.startAt, range.endAt))
                }
                if (d.review) {
                    PanelCard {
                        SectionHeading(stringResource(R.string.ui_reservation_use))
                        InfoLine(stringResource(R.string.reserve_select_purpose), purpose.name)
                        InfoLine(stringResource(R.string.request_participants), d.participants)
                        state.organizations
                            .find { it.id == d.orgId }
                            ?.let { InfoLine(stringResource(R.string.reserve_org), it.name) }
                        if (d.detail.isNotBlank())
                            InfoLine(stringResource(R.string.request_purpose), d.detail)
                        if (d.frequency != null) {
                            InfoLine(
                                stringResource(R.string.reserve_repeat),
                                stringResource(
                                    when (d.frequency) {
                                        "DAILY" -> R.string.reserve_daily
                                        "MONTHLY" -> R.string.reserve_monthly
                                        else -> R.string.reserve_weekly
                                    }
                                ),
                            )
                            if (d.count.isNotEmpty())
                                InfoLine(stringResource(R.string.reserve_occurrences), d.count)
                            d.until?.let {
                                InfoLine(stringResource(R.string.reserve_until), it.toString())
                            }
                        }
                    }
                    val answers = editableValues(purpose.fields, d.fields)
                    if (answers.isNotEmpty())
                        ContentSection {
                            SectionHeading(stringResource(R.string.ui_reservation_answers))
                            ReviewAnswers(
                                purpose.fields,
                                answers,
                                mapOf(d.room.id to d.room.displayName, user.id to user.name) +
                                    listOfNotNull(
                                            d.room.locationId?.let {
                                                it to (d.room.locationName ?: it)
                                            }
                                        )
                                        .toMap(),
                            )
                        }
                    if (state.conflict)
                        ContentSection {
                            Text(
                                stringResource(R.string.reserve_conflict),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            for (code in state.conflictReasons) {
                                val reason =
                                    when (code) {
                                        "RESOURCE_BOOKED" -> R.string.ui_conflict_booked
                                        "RESOURCE_CLOSED" -> R.string.ui_conflict_closed
                                        "RESOURCE_UNAVAILABLE",
                                        "SPACE_STATUS_UNAVAILABLE" ->
                                            R.string.ui_conflict_unavailable
                                        else -> null
                                    }
                                reason?.let { SupportingText(stringResource(it)) }
                            }
                            if (state.alternatives.isNotEmpty())
                                SectionHeading(stringResource(R.string.ui_alternatives))
                            for (room in state.alternatives) {
                                TextButton(
                                    {
                                        d.room = room
                                        d.review = false
                                    },
                                    Modifier.fillMaxWidth(),
                                ) {
                                    SupportingText(room.displayName)
                                }
                            }
                            val times =
                                state.alternativeTimes.filter {
                                    Instant.parse(it.startAt) > Instant.now()
                                }
                            if (times.isNotEmpty())
                                SectionHeading(stringResource(R.string.ui_alternative_times))
                            for (slot in times) TextButton(
                                {
                                    val from = Instant.parse(slot.startAt).atZone(campusZone)
                                    val to = Instant.parse(slot.endAt).atZone(campusZone)
                                    d.date = from.toLocalDate()
                                    d.start = from.toLocalTime()
                                    d.endDate = to.toLocalDate()
                                    d.end = to.toLocalTime()
                                    d.review = false
                                },
                                Modifier.fillMaxWidth(),
                            ) {
                                SupportingText(rangeLabel(slot.startAt, slot.endAt))
                            }
                        }
                } else {
                    PanelCard {
                        SectionHeading(stringResource(R.string.ui_reservation_time))
                        Text(
                            stringResource(R.string.rooms_start),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DateControl(R.string.rooms_start, d.date, Modifier.weight(1f)) {
                                if (d.date == d.endDate || it > d.endDate) d.endDate = it
                                d.date = it
                            }
                            TimeControl(R.string.rooms_start, d.start, Modifier.weight(1f)) {
                                d.start = it
                            }
                        }
                        Text(
                            stringResource(R.string.rooms_end),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DateControl(R.string.rooms_end, d.endDate, Modifier.weight(1f)) {
                                d.endDate = it
                            }
                            TimeControl(R.string.rooms_end, d.end, Modifier.weight(1f)) {
                                d.end = it
                            }
                        }
                        if (d.validation && !validRange)
                            Text(
                                stringResource(R.string.ui_time_error),
                                color = MaterialTheme.colorScheme.error,
                            )
                    }
                    PanelCard {
                        SectionHeading(stringResource(R.string.ui_reservation_use))
                        if (model.editing == null)
                            ChoiceMenu(
                                stringResource(R.string.reserve_select_purpose) +
                                    " · " +
                                    purpose.name,
                                state.purposes,
                                Purpose::name,
                                d::choose,
                            )
                        else Text(purpose.name)
                        OutlinedTextField(
                            d.participants,
                            { if (it.length <= 9 && it.all(Char::isDigit)) d.participants = it },
                            Modifier.fillMaxWidth(),
                            singleLine = true,
                            isError = d.validation && !validPeople,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            supportingText =
                                if (capacity != null)
                                    ({ Text(stringResource(R.string.ui_room_seats, capacity)) })
                                else null,
                            label = { Text(stringResource(R.string.request_participants)) },
                        )
                        OutlinedTextField(
                            d.detail,
                            { if (it.length <= 500) d.detail = it },
                            Modifier.fillMaxWidth(),
                            isError = d.validation && !validPurpose,
                            minLines = 2,
                            label = { Text(stringResource(R.string.request_purpose)) },
                        )
                        if (purpose.settings.requireOrg && model.editing == null) {
                            ChoiceMenu(
                                stringResource(R.string.reserve_org) +
                                    " · " +
                                    state.organizations.find { it.id == d.orgId }?.name.orEmpty(),
                                state.organizations,
                                Lookup::name,
                            ) {
                                d.orgId = it.id
                            }
                            if (state.organizations.isEmpty())
                                TextButton(model::organizations) {
                                    Text(stringResource(R.string.retry))
                                }
                        }
                        val pickers =
                            mapOf(
                                "PICKER_LOCATION" to
                                    listOfNotNull(
                                        d.room.locationId?.let {
                                            Option(it, d.room.locationName ?: it)
                                        }
                                    ),
                                "PICKER_RESOURCE" to
                                    listOf(
                                        Option(d.room.id, d.room.name ?: d.room.code ?: d.room.id)
                                    ),
                                "PICKER_USER" to listOf(Option(user.id, user.name)),
                            )
                        key(purpose.key) {
                            FormFields(purpose.fields, d.fields, pickers, model::upload) {
                                d.fields = it
                            }
                        }
                    }
                    if (model.editing == null && purpose.settings.allowRecurrence)
                        RecurrenceControls(d)
                    if (d.validation)
                        Text(
                            stringResource(R.string.reserve_required),
                            color = MaterialTheme.colorScheme.error,
                        )
                }
            }
        }
        if (receipt != null)
            ActionBar {
                if (openReceipt != null) {
                    PrimaryAction(stringResource(R.string.ui_view_booking)) {
                        openReceipt(receipt.id)
                    }
                    TextButton(close, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.request_dismiss))
                    }
                } else PrimaryAction(stringResource(R.string.request_dismiss), action = close)
            }
        else if (purpose != null)
            ActionBar {
                val enabled = !state.busy && state.uploads == 0
                if (d.review) {
                    TextButton(back, Modifier.fillMaxWidth(), enabled = enabled) {
                        Text(stringResource(R.string.ui_edit_request))
                    }
                    PrimaryAction(
                        stringResource(R.string.reserve_send),
                        enabled && !state.conflict,
                    ) {
                        val recurrence =
                            d.frequency?.let {
                                buildJsonObject {
                                    put("frequency", it)
                                    put("interval", d.interval.toInt())
                                    d.count.toIntOrNull()?.let { put("count", it) }
                                    d.until?.let { put("untilDate", it.toString()) }
                                    if (it == "WEEKLY" && d.days.isNotEmpty())
                                        put(
                                            "daysOfWeek",
                                            JsonArray(d.days.sorted().map(::JsonPrimitive)),
                                        )
                                }
                            }
                        model.send(
                            d.room,
                            range,
                            purpose,
                            d.participants.toInt(),
                            d.detail,
                            d.orgId,
                            editableValues(purpose.fields, d.fields),
                            recurrence,
                            locale,
                        )
                    }
                } else
                    PrimaryAction(stringResource(R.string.reserve_review), enabled) {
                        val valid =
                            validRange &&
                                validPeople &&
                                validPurpose &&
                                validOrg &&
                                validRecurrence &&
                                validFields(purpose.fields, d.fields)
                        d.validation = !valid
                        d.review = valid
                        if (valid) model.clearPreflight()
                    }
            }
    }
}

@Composable
private fun ReviewAnswers(
    fields: List<FormField>,
    answers: JsonObject,
    names: Map<String, String>,
) {
    for (field in fields) {
        when (val value = answers[field.key]) {
            is JsonPrimitive -> {
                val text =
                    when (field.type) {
                        "FILE" -> stringResource(R.string.reserve_uploaded)
                        "BOOLEAN" ->
                            stringResource(
                                if (value.booleanOrNull == true) R.string.reserve_yes
                                else R.string.reserve_no
                            )
                        "SELECT" ->
                            field.options.find { it.value == value.contentOrNull }?.label
                                ?: value.content
                        "PICKER_RESOURCE",
                        "PICKER_LOCATION",
                        "PICKER_USER" -> names[value.content] ?: value.content
                        "DATE",
                        "DATETIME" ->
                            runCatching {
                                    if (field.type == "DATE")
                                        LocalDate.parse(value.content)
                                            .format(
                                                java.time.format.DateTimeFormatter.ofPattern(
                                                    "dd/MM/yyyy"
                                                )
                                            )
                                    else
                                        com.example.csvc_umt.feature.requests.localTime(
                                            value.content
                                        )
                                }
                                .getOrDefault(value.content)
                        else -> value.content
                    }
                InfoLine(field.label, text)
            }
            is JsonObject -> {
                Text(field.label, style = MaterialTheme.typography.titleSmall)
                ReviewAnswers(field.children, value, names)
            }
            is JsonArray -> {
                Text(field.label, style = MaterialTheme.typography.titleSmall)
                for (row in value.filterIsInstance<JsonObject>()) ReviewAnswers(
                    field.children,
                    row,
                    names,
                )
            }
            null -> Unit
        }
    }
}
