package com.example.csvc_umt.feature.requests.data

import com.example.csvc_umt.core.session.Session
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.*

@Serializable
internal data class Booking(
    val id: String,
    val version: Int,
    val status: String,
    val requesterId: String,
    val resourceId: String,
    val startAt: String,
    val endAt: String,
    val code: String? = null,
    val resourceName: String? = null,
    val locationName: String? = null,
    val purpose: String? = null,
    val participants: Int? = null,
    val decisionComment: String? = null,
    val cancellationReason: String? = null,
    val bookingPurposeKey: String? = null,
    val formData: JsonObject? = null,
    val pendingChangeRequest: Boolean = false,
)

