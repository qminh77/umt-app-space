package com.example.csvc_umt.feature.rooms.data

import com.example.csvc_umt.core.session.Session
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.ResponseBody
import retrofit2.http.*

@Serializable
internal data class Room(
    val id: String,
    val name: String? = null,
    val code: String? = null,
    val capacity: Int? = null,
    val locationId: String? = null,
    val locationName: String? = null,
    val typeId: String? = null,
    val typeName: String? = null,
    val status: String? = null,
    val isAvailable: Boolean? = null,
    val functionName: String? = null,
    val orgName: String? = null,
)

@Serializable
internal data class Closure(
    val id: String,
    val startsAt: String,
    val endsAt: String,
    val status: String,
    val reason: String? = null,
)

