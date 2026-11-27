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

@Serializable
internal data class ChangeContext(
    val decisionTasks: List<DecisionTask>,
    val workflow: ChangeWorkflow? = null,
    val unavailableReason: String? = null,
    val before: BeforeChange? = null,
)

@Serializable
internal data class BeforeChange(
    val resourceName: String? = null,
    val startAt: String? = null,
    val endAt: String? = null,
    val purpose: String? = null,
    val participants: Int? = null,
)

@Serializable internal data class ChangeWorkflow(val tasks: List<ChangeStep> = emptyList())

@Serializable
internal data class ChangeStep(val taskId: String, val allowRequestChanges: Boolean = true)

internal interface ChangeApi {
    @GET("bookings/{id}/amendments")
    suspend fun amendments(@Tag s: Session, @Path("id") id: String): List<ChangeRequest>

    @GET("bookings/{id}/interventions")
    suspend fun interventions(@Tag s: Session, @Path("id") id: String): List<ChangeRequest>

    @GET("bookings/{id}/amendment-resources")
    suspend fun options(
        @Tag s: Session,
        @Path("id") id: String,
        @Query("search") search: String?,
    ): ChangeOptions

    @GET("bookings/{id}/change-requests/{requestId}/context")
    suspend fun context(
        @Tag s: Session,
        @Path("id") id: String,
        @Path("requestId") requestId: String,
    ): ChangeContext

    @POST("bookings/{id}/amendments")
    suspend fun amend(@Tag s: Session, @Path("id") id: String, @Body body: JsonObject)

    @POST("bookings/{id}/interventions")
    suspend fun intervene(@Tag s: Session, @Path("id") id: String, @Body body: JsonObject)

    @POST("bookings/amendments/{requestId}/resubmit")
    suspend fun resubmit(@Tag s: Session, @Path("requestId") id: String, @Body body: JsonObject)

    @POST("bookings/amendments/{requestId}/decision")
    suspend fun decideAmendment(
        @Tag s: Session,
        @Path("requestId") id: String,
        @Body body: JsonObject,
    )

    @POST("bookings/interventions/{requestId}/decision")
    suspend fun decideIntervention(
        @Tag s: Session,
        @Path("requestId") id: String,
        @Body body: JsonObject,
    )
}
