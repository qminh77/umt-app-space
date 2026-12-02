package com.example.csvc_umt.feature.requests

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.SupportingText
import com.example.csvc_umt.feature.requests.data.Booking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

@Composable
internal fun OccurrenceLabel(booking: Booking) {
    val occurrence = (booking.formData?.get("occurrence") as? JsonPrimitive)?.intOrNull ?: return
    val count = (booking.formData["occurrenceCount"] as? JsonPrimitive)?.intOrNull ?: return
    if (count > 1 && occurrence in 1..count)
        SupportingText(stringResource(R.string.ui_recurrence_occurrence, occurrence, count))
}
