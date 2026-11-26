package com.example.csvc_umt.feature.reservation

import androidx.compose.runtime.*
import com.example.csvc_umt.feature.requests.data.Booking
import com.example.csvc_umt.feature.reservation.data.Purpose
import com.example.csvc_umt.feature.rooms.campusZone
import com.example.csvc_umt.feature.rooms.data.Room
import com.example.csvc_umt.feature.rooms.data.TimeRange
import java.time.*
import kotlinx.serialization.json.JsonObject

internal data class EditorTarget(
    val room: Room,
    val range: TimeRange?,
    val booking: Booking? = null,
)

/** Retained in the screen ViewModel across a configuration change; never persisted to disk. */
internal class ReservationDraft(target: EditorTarget) {
    private val initialStart =
        target.range?.let { Instant.parse(it.startAt).atZone(campusZone) }
            ?: ZonedDateTime.now(campusZone).plusHours(1).withMinute(0).withSecond(0).withNano(0)
    private val initialEnd =
        target.range?.let { Instant.parse(it.endAt).atZone(campusZone) }
            ?: initialStart.plusHours(1)
    var room by mutableStateOf(target.room)
    var date by mutableStateOf(initialStart.toLocalDate())
    var endDate by mutableStateOf(initialEnd.toLocalDate())
    var start by mutableStateOf(initialStart.toLocalTime())
    var end by mutableStateOf(initialEnd.toLocalTime())
    var purposeKey by mutableStateOf(target.booking?.bookingPurposeKey.orEmpty())
    var orgId by mutableStateOf<String?>(null)
    var detail by mutableStateOf(target.booking?.purpose.orEmpty())
    var participants by mutableStateOf(target.booking?.participants?.toString().orEmpty())
    var fields by mutableStateOf(target.booking?.formData ?: JsonObject(emptyMap()))
    var frequency by mutableStateOf<String?>(null)
    var days by mutableStateOf(emptySet<Int>())
    var until by mutableStateOf<LocalDate?>(null)
    var interval by mutableStateOf("1")
    var count by mutableStateOf("")
    var review by mutableStateOf(false)
    var validation by mutableStateOf(false)

    fun choose(purpose: Purpose) {
        if (purposeKey == purpose.key) return
        purposeKey = purpose.key
        fields = JsonObject(emptyMap())
        orgId = null
        frequency = null
        days = emptySet()
        until = null
        validation = false
    }
}
