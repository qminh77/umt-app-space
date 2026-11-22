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

@Serializable internal data class ClosurePage(val items: List<Closure>, val totalPages: Int)

@Serializable internal data class RoomPage(val items: List<Room>, val totalPages: Int)

@Serializable internal data class Availability(val resources: List<Room>, val totalPages: Int)

@Serializable
internal data class Lookup(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val code: String? = null,
    val status: String? = null,
)

@Serializable internal data class Profile(val resource: Room, val profile: Space? = null)

@Serializable
internal data class Space(
    val functionName: String? = null,
    val areaSqm: String? = null,
    val usableCapacity: Int? = null,
    val operatingStatus: String? = null,
)

@Serializable
internal data class Asset(
    val id: String,
    val title: String? = null,
    val code: String? = null,
    val quantity: Int? = null,
)

@Serializable
internal data class Photo(val id: String, val originalName: String, val byteSize: Long)

@Serializable
internal data class CalendarEvent(
    val id: String,
    val resourceId: String,
    val title: String? = null,
    val startAt: String,
    val endAt: String,
    val resourceName: String? = null,
    val description: String? = null,
    val source: String? = null,
    val externalId: String? = null,
    val typeName: String? = null,
    val status: String? = null,
    val attrs: JsonObject? = null,
) {
    val bookingId: String?
        get() =
            when (source) {
                "BOOKING" ->
                    ((attrs?.get("bookingId") as? JsonPrimitive)?.contentOrNull
                            ?: externalId?.substringBefore(':'))
                        ?.takeIf { id ->
                            runCatching {
                                    java.util.UUID.fromString(id).toString() == id.lowercase()
                                }
                                .getOrDefault(false)
                        }
                else -> null
            }
}

@Serializable
internal data class EventPage(val items: List<CalendarEvent>, val nextCursor: String? = null)

@Serializable
internal data class Slot(
    val startAt: String,
    val endAt: String,
    val status: String,
    val eventTitle: String? = null,
)

@Serializable internal data class DaySlots(val slots: List<Slot>)

@Serializable internal data class ConflictInput(val rooms: List<RoomSlot>)

@Serializable internal data class RoomSlot(val resourceId: String, val slot: TimeRange)

@Serializable internal data class TimeRange(val startAt: String, val endAt: String)

@Serializable
internal data class SlotRequest(val resourceId: String, val startAt: String, val endAt: String)

@Serializable
internal data class Conflict(
    val hasConflict: Boolean,
    val conflicts: List<ConflictReason> = emptyList(),
)

@Serializable internal data class ConflictReason(val code: String)

@Serializable
internal data class Alternatives(
    val alternativeRooms: List<Room>,
    val alternativeTimeSlots: List<TimeRange> = emptyList(),
)

internal interface RoomsApi {
    @GET("resources")
    suspend fun list(@Tag s: Session, @QueryMap query: Map<String, String>): RoomPage

    @GET("locations") suspend fun locations(@Tag s: Session): List<Lookup>

    @GET("resource-types") suspend fun types(@Tag s: Session): List<Lookup>

    @GET("resources/{id}/space-profile")
    suspend fun profile(@Tag s: Session, @Path("id") id: String): Profile

    @GET("resources/{id}/closures")
    suspend fun closures(
        @Tag s: Session,
        @Path("id") id: String,
        @QueryMap query: Map<String, String>,
    ): ClosurePage

    @GET("event-types") suspend fun eventTypes(@Tag s: Session): List<Lookup>

    @GET("resources/{id}/assets")
    suspend fun assets(@Tag s: Session, @Path("id") id: String): List<Asset>

    @GET("resources/{id}/images")
    suspend fun images(@Tag s: Session, @Path("id") id: String): List<Photo>

    @GET("resources/{id}/booking-images")
    suspend fun bookingImages(@Tag s: Session, @Path("id") id: String): List<Photo>

    @Streaming
    @GET("resources/{id}/images/{image}/content")
    suspend fun image(
        @Tag s: Session,
        @Path("id") id: String,
        @Path("image") image: String,
    ): ResponseBody

    @Streaming
    @GET("resources/{id}/booking-images/{image}/content")
    suspend fun bookingImage(
        @Tag s: Session,
        @Path("id") id: String,
        @Path("image") image: String,
    ): ResponseBody

    @GET("calendar/availability")
    suspend fun available(@Tag s: Session, @QueryMap query: Map<String, String>): Availability

    @GET("calendar-events")
    suspend fun events(@Tag s: Session, @QueryMap query: Map<String, String>): EventPage

    @GET("calendar/day-slots")
    suspend fun slots(
        @Tag s: Session,
        @Query("resourceId") id: String,
        @Query("date") date: String,
    ): DaySlots

    @POST("calendar/conflicts/check")
    suspend fun check(@Tag s: Session, @Body input: ConflictInput): Conflict

    @POST("calendar/alternatives")
    suspend fun alternatives(@Tag s: Session, @Body input: SlotRequest): Alternatives
}
