package com.example.csvc_umt.feature.reservation.data

import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.rooms.data.Lookup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.*

@Serializable internal data class Option(val value: String, val label: String)

@Serializable
internal data class FormField(
    val key: String,
    val type: String,
    val label: String,
    val required: Boolean = false,
    val hidden: Boolean = false,
    val readOnly: Boolean = false,
    val repeatable: Boolean = false,
    val min: Double? = null,
    val max: Double? = null,
    val maxLength: Int? = null,
    val options: List<Option> = emptyList(),
    val children: List<FormField> = emptyList(),
)

@Serializable
internal data class PurposeSettings(
    val allowedChannels: List<String>,
    val allowRecurrence: Boolean,
    val maxRecurrenceOccurrences: Int,
    val requireOrg: Boolean,
    val requirePurposeDetail: Boolean,
    val maxAdvanceDays: Int,
    val minDurationMinutes: Int? = null,
    val maxDurationMinutes: Int? = null,
    val maxParticipants: Int? = null,
)

@Serializable
internal data class Purpose(
    val key: String,
    val name: String,
    val settings: PurposeSettings,
    val formConfigId: String? = null,
    val formFields: List<FormField> = emptyList(),
) {
    val fields
        get() =
            if (formConfigId == null) emptyList()
            else
                formFields.filter {
                    !it.hidden &&
                        !it.readOnly &&
                        it.key !in setOf("participantCount", "purposeDetail")
                }
}

@Serializable
internal data class Receipt(
    val id: String,
    val code: String? = null,
    val version: Int,
    val occurrenceCount: Int = 1,
)

@Serializable
internal data class Upload(val fileName: String, val contentType: String, val data: String)

@Serializable internal data class Attachment(val id: String, val name: String)

@Serializable internal data class PolicyResult(val violation: Violation?)

@Serializable internal data class Violation(val code: String)

@Serializable internal data class Version(val version: Int)

internal interface ReservationApi {
    @GET("bookings/purposes") suspend fun purposes(@Tag s: Session): List<Purpose>

    @GET("org-units") suspend fun organizations(@Tag s: Session): List<Lookup>

    @GET("bookings/{id}/purpose")
    suspend fun purposeFor(@Tag s: Session, @Path("id") id: String): Purpose

    @POST("bookings/policy-check")
    suspend fun policy(@Tag s: Session, @Body body: JsonObject): PolicyResult

    @POST("bookings")
    suspend fun create(
        @Tag s: Session,
        @Header("X-Idempotency-Key") key: String,
        @Body body: JsonObject,
    ): Receipt

    @POST("bookings/form-files") suspend fun upload(@Tag s: Session, @Body body: Upload): Attachment

    @PATCH("bookings/{id}")
    suspend fun update(@Tag s: Session, @Path("id") id: String, @Body body: JsonObject): Version

    @POST("bookings/{id}/submit")
    suspend fun submit(@Tag s: Session, @Path("id") id: String, @Body version: Version): Receipt
}
