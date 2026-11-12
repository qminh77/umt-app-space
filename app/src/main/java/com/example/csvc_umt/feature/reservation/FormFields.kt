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

