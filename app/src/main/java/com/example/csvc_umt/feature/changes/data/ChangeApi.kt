package com.example.csvc_umt.feature.changes.data

import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.requests.data.DecisionTask
import com.example.csvc_umt.feature.rooms.data.Room
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.*

@Serializable
internal data class ChangeRequest(
    val id: String,
    val code: String,
    val status: String,
    val version: Int,
    val requestedBy: String,
    val reason: String,
    val createdAt: String,
    val operation: String? = null,
    val proposedResourceId: String? = null,
    val proposedResourceName: String? = null,
    val proposedStartAt: String? = null,
    val proposedEndAt: String? = null,
    val proposedParticipants: Int? = null,
    val proposedPurpose: String? = null,
    val proposedFormData: JsonObject? = null,
    val payload: JsonObject? = null,
)

@Serializable internal data class ChangeOptions(val items: List<Room>)

