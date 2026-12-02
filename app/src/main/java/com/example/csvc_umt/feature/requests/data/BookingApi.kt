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

@Serializable
internal data class BookingPage(val items: List<Booking>, val page: Int, val totalPages: Int)

@Serializable
internal data class TimelineItem(
    val id: String,
    val action: String,
    val actorName: String? = null,
    val reason: String? = null,
    val createdAt: String,
)

@Serializable internal data class Timeline(val items: List<TimelineItem>)

@Serializable
internal data class DecisionTask(
    val taskId: String,
    val stepName: String,
    val override: Boolean = false,
)

@Serializable
internal data class Decision(val version: Int, val action: String, val comment: String? = null)

@Serializable internal data class Cancellation(val version: Int, val reason: String)

@Serializable
internal data class BookingMinutes(
    val id: String,
    val entityId: String,
    val entityType: String,
    val documentType: String,
    val status: String,
    val resultFileId: String? = null,
    val supersededByArtifactId: String? = null,
    val revokedAt: String? = null,
) {
    fun belongsTo(booking: Booking) =
        booking.status in setOf("APPROVED", "COMPLETED") &&
            entityType == "BOOKING" && entityId == booking.id &&
            documentType == "BOOKING_MINUTES" && supersededByArtifactId == null

    val readable: Boolean
        get() = status == "READY" && revokedAt == null && !resultFileId.isNullOrBlank() &&
            id.matches(Regex("[0-9a-fA-F]{8}-(?:[0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}"))
}

@Serializable internal data class MinutesPage(val items: List<BookingMinutes>, val totalPages: Int)

internal interface BookingApi {
    @GET("documents/artifacts?entityType=BOOKING&documentType=BOOKING_MINUTES")
    suspend fun minutes(
        @Tag session: Session,
        @Query("entityId") bookingId: String,
        @Query("page") page: Int,
    ): MinutesPage

    @Streaming
    @Headers("Accept: application/pdf")
    @GET("documents/artifacts/{id}/file")
    suspend fun minutesFile(@Tag session: Session, @Path("id") id: String): okhttp3.ResponseBody


    @GET("bookings")
    suspend fun list(@Tag session: Session, @QueryMap query: Map<String, String>): BookingPage

    @GET("bookings/{id}") suspend fun detail(@Tag session: Session, @Path("id") id: String): Booking

    @GET("bookings/{id}/timeline")
    suspend fun timeline(@Tag session: Session, @Path("id") id: String): Timeline

    @GET("bookings/{id}/decision-tasks")
    suspend fun tasks(@Tag session: Session, @Path("id") id: String): List<DecisionTask>

    @POST("bookings/{id}/decision")
    suspend fun decide(@Tag session: Session, @Path("id") id: String, @Body body: Decision)

    @POST("bookings/{id}/cancel")
    suspend fun cancel(@Tag session: Session, @Path("id") id: String, @Body body: Cancellation)
}
