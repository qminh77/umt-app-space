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
    val workflowState: String? = null,
    val workflow: WorkflowStatus? = null,
    val roomOpenedAt: String? = null,
    val roomClosedAt: String? = null,
    val allowedActions: List<String> = emptyList(),
    val resourceIds: List<String> = emptyList(),
    val operationPolicy: OpeningPolicy? = null,
    val assetLoanSummary: LoanSummary? = null,
    val requesterName: String? = null,
    val canCancel: Boolean? = null,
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
internal enum class PublicationStatus {
    SOURCE_NOT_READY, NOT_ISSUED, QUEUED, PROCESSING, READY, FAILED, REVOKED
}

@Serializable
internal data class Publication(val status: PublicationStatus, val artifactId: String? = null)

@Serializable
internal data class DocumentRecord(val artifactId: String, val documentType: String)

@Serializable
internal data class BookingRecords(val records: List<DocumentRecord>)

internal data class BookingMinutes(
    val bookingId: String,
    val status: PublicationStatus,
    val record: DocumentRecord? = null,
) {
    val readable: Boolean
        get() = status == PublicationStatus.READY && record?.documentType == "BOOKING_MINUTES" &&
            record.artifactId.matches(Regex("[0-9a-fA-F]{8}-(?:[0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}"))
}

internal interface BookingApi {
    @GET("bookings/operations-policy")
    suspend fun openingPolicy(@Tag session: Session): OpeningPolicy

    @GET("bookings/{id}/asset-loans")
    suspend fun loans(@Tag session: Session, @Path("id") id: String): List<OpeningLoan>

    @POST("bookings/{id}/operation")
    suspend fun openRoom(@Tag session: Session, @Path("id") id: String, @Body body: OpenRoomBody): Unit

    @GET("documents/business/BOOKING/{id}/publication")
    suspend fun publication(@Tag session: Session, @Path("id") id: String): Publication

    @GET("documents/business/BOOKING/{id}/record")
    suspend fun records(@Tag session: Session, @Path("id") id: String): BookingRecords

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
