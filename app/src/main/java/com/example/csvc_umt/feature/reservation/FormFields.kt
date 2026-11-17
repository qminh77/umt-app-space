package com.example.csvc_umt.feature.reservation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.csvc_umt.R
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.reservation.data.*
import com.example.csvc_umt.feature.rooms.campusZone
import java.time.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

internal fun editableValues(fields: List<FormField>, values: JsonObject): JsonObject =
    buildJsonObject {
        for (field in fields.filterNot { it.hidden || it.readOnly }) {
            val value = values[field.key] ?: continue
            if (field.type in listOf("NUMBER", "DURATION", "QUANTITY")) {
                val raw = (value as? JsonPrimitive)?.contentOrNull ?: continue
                val number = raw.toDoubleOrNull()?.takeIf { it.isFinite() } ?: continue
                put(field.key, number)
            } else if (field.type != "GROUP") put(field.key, value)
            else if (field.repeatable && value is JsonArray)
                put(
                    field.key,
                    JsonArray(
                        value.filterIsInstance<JsonObject>().map {
                            editableValues(field.children, it)
                        }
                    ),
                )
            else if (value is JsonObject) put(field.key, editableValues(field.children, value))
        }
    }

internal fun validFields(fields: List<FormField>, values: JsonObject): Boolean =
    fields
        .filterNot { it.hidden || it.readOnly }
        .all { f ->
            val value = values[f.key]
            val raw = (value as? JsonPrimitive)?.contentOrNull
            when {
                value == null || value == JsonNull || raw?.isBlank() == true -> !f.required
                f.type == "GROUP" && f.repeatable ->
                    value is JsonArray &&
                        (!f.required || value.isNotEmpty()) &&
                        value.all { it is JsonObject && validFields(f.children, it) }
                f.type == "GROUP" -> value is JsonObject && validFields(f.children, value)
                f.type in listOf("NUMBER", "QUANTITY", "DURATION") ->
                    raw?.toDoubleOrNull()?.let {
                        it.isFinite() &&
                            (f.min == null || it >= f.min) &&
                            (f.max == null || it <= f.max)
                    } == true
                f.type == "BOOLEAN" ->
                    value is JsonPrimitive && !value.isString && value.booleanOrNull != null
                f.type == "SELECT" -> f.options.any { it.value == raw }
                else -> raw != null && (f.maxLength == null || raw.length <= f.maxLength)
            }
        }

@Composable
internal fun FormFields(
    fields: List<FormField>,
    values: JsonObject,
    pickers: Map<String, List<Option>>,
    upload: suspend (Uri) -> ApiResult<Attachment>,
    change: (JsonObject) -> Unit,
) {
    for (field in fields.filterNot { it.hidden || it.readOnly }) key(field.key) {
        val value = values[field.key]
        val raw = (value as? JsonPrimitive)?.content.orEmpty()
        val label = field.label + if (field.required) " *" else ""
        val update: (JsonElement?) -> Unit = { next ->
            change(
                JsonObject(
                    values.toMutableMap().apply {
                        if (next == null) remove(field.key) else put(field.key, next)
                    }
                )
            )
        }
        when (field.type) {
            "GROUP" -> {
                Text(label, style = MaterialTheme.typography.titleMedium)
                if (field.repeatable) {
                    val rows = (value as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
                    rows.forEachIndexed { index, row ->
                        FormFields(field.children, row, pickers, upload) { new ->
                            update(JsonArray(rows.toMutableList().apply { set(index, new) }))
                        }
                        TextButton({
                            update(JsonArray(rows.filterIndexed { i, _ -> i != index }))
                        }) {
                            Text(stringResource(R.string.reserve_remove_row))
                        }
                    }
                    OutlinedButton({ update(JsonArray(rows + JsonObject(emptyMap()))) }) {
                        Text(stringResource(R.string.reserve_add_row))
                    }
                } else
                    FormFields(
                        field.children,
                        value as? JsonObject ?: JsonObject(emptyMap()),
                        pickers,
                        upload,
                        update,
                    )
            }
            "SELECT",
            "PICKER_LOCATION",
            "PICKER_RESOURCE",
            "PICKER_USER" -> {
                val options =
                    if (field.type == "SELECT") field.options else pickers[field.type].orEmpty()
                ChoiceMenu(
                    label + " · " + options.find { it.value == raw }?.label.orEmpty(),
                    options,
                    Option::label,
                ) {
                    update(JsonPrimitive(it.value))
                }
            }
            "BOOLEAN" -> {
                val options =
                    listOf(
                        Option("true", stringResource(R.string.reserve_yes)),
                        Option("false", stringResource(R.string.reserve_no)),
                    )
                ChoiceMenu(
                    label + " · " + options.find { it.value == raw }?.label.orEmpty(),
                    options,
                    Option::label,
                ) {
                    update(JsonPrimitive(it.value.toBoolean()))
                }
            }
            "FILE" -> FileField(label, raw, upload) { update(JsonPrimitive(it)) }
            "DATE",
            "DATETIME" -> {
                val local = runCatching { Instant.parse(raw).atZone(campusZone) }.getOrNull()
                val date =
                    local?.toLocalDate()
                        ?: runCatching { LocalDate.parse(raw) }.getOrNull()
                        ?: LocalDate.now(campusZone)
                val time = local?.toLocalTime() ?: LocalTime.NOON
                Text(label + if (raw.isNotBlank()) " · $raw" else "")
                DateControl(R.string.rooms_date, date) {
                    update(
                        JsonPrimitive(
                            if (field.type == "DATE") it.toString()
                            else it.atTime(time).atZone(campusZone).toInstant().toString()
                        )
                    )
                }
                if (field.type == "DATETIME")
                    TimeControl(R.string.rooms_start, time) {
                        update(
                            JsonPrimitive(date.atTime(it).atZone(campusZone).toInstant().toString())
                        )
                    }
            }
            else ->
                OutlinedTextField(
                    raw,
                    { text ->
                        if (text.isEmpty()) update(null)
                        else if (field.maxLength == null || text.length <= field.maxLength)
                            update(JsonPrimitive(text))
                    },
                    Modifier.fillMaxWidth(),
                    label = { Text(label) },
                    singleLine = field.type != "TEXTAREA",
                )
        }
    }
}

@Composable
private fun FileField(
    label: String,
    id: String,
    upload: suspend (Uri) -> ApiResult<Attachment>,
    change: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val latestChange by rememberUpdatedState(change)
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<ApiError?>(null) }
    var name by remember { mutableStateOf("") }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null)
                scope.launch {
                    busy = true
                    error = null
                    try {
                        when (val result = upload(uri)) {
                            is ApiResult.Success -> {
                                name = result.value.name
                                latestChange(result.value.id)
                            }
                            is ApiResult.Failure -> error = result.error
                        }
                    } finally {
                        busy = false
                    }
                }
        }
    Text(label)
    if (id.isNotEmpty()) Text(name.ifEmpty { stringResource(R.string.reserve_uploaded) })
    error?.let { Text(stringResource(errorMessage(it))) }
    OutlinedButton({ picker.launch(arrayOf("*/*")) }, enabled = !busy) {
        Text(stringResource(R.string.reserve_file))
    }
    if (busy) LinearProgressIndicator()
}
