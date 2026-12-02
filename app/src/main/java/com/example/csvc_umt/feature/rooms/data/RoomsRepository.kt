package com.example.csvc_umt.feature.rooms.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.account.data.AccountRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException

internal data class RoomFilter(
    val search: String = "",
    val location: String? = null,
    val type: String? = null,
    val slot: TimeRange? = null,
    val participants: Int? = null,
    val equipment: String = "",
)

internal data class CalendarFilter(
    val room: Room? = null,
    val locationId: String? = null,
    val typeId: String? = null,
    val status: String? = null,
)

internal class RoomsRepository(private val api: RoomsApi, private val account: AccountRepository) {
    suspend fun rooms(s: Session, filter: RoomFilter, page: Int) =
        account.authorized(s, true) {
            val pagination = PageQuery(page)
            val query = pagination.parameters().toMutableMap()
            if (filter.search.isNotBlank()) query["search"] = filter.search.trim()
            filter.location?.let { query["locationId"] = it }
            if (filter.slot == null) {
                filter.type?.let { query["typeId"] = it }
                if (filter.location != null) query["locationMode"] = "SUBTREE"
                api.list(s, query)
            } else {
                filter.type?.let { query["resourceTypeId"] = it }
                query["startAt"] = filter.slot.startAt
                query["endAt"] = filter.slot.endAt
                filter.participants?.let { query["participants"] = it.toString() }
                val equipment = filter.equipment.trim()
                if (equipment.isNotEmpty()) {
                    return@authorized roomsWithAsset(s, query, pagination, equipment)
                }
                val result = api.available(s, query)
                RoomPage(result.resources, result.totalPages)
            }
        }

    private suspend fun roomsWithAsset(
        session: Session,
        query: Map<String, String>,
        pagination: PageQuery,
        keyword: String,
    ): RoomPage {
        val matches = mutableListOf<Room>()
        var sourcePage = 1
        do {
            val result = api.available(session, query + ("page" to sourcePage.toString()))
            matches += result.resources.filter { hasAsset(session, it.id, keyword) }
            sourcePage++
        } while (sourcePage <= result.totalPages)
        val offset = (pagination.page - 1) * pagination.limit
        val pages = (matches.size + pagination.limit - 1) / pagination.limit
        return RoomPage(matches.drop(offset).take(pagination.limit), pages.coerceAtLeast(1))
    }

    private suspend fun hasAsset(session: Session, roomId: String, keyword: String): Boolean =
        try {
            api.assets(session, roomId).any { asset ->
                asset.title?.contains(keyword, ignoreCase = true) == true ||
                    asset.code?.contains(keyword, ignoreCase = true) == true
            }
        } catch (error: HttpException) {
            // Booking scope can include rooms whose inventory the user cannot view.
            if (error.code() != 403 && error.code() != 404) throw error
            error.response()?.errorBody()?.close()
            false
        }

    suspend fun locations(s: Session) = account.authorized(s, true) { api.locations(s) }

    suspend fun types(s: Session) = account.authorized(s, true) { api.types(s) }

    suspend fun profile(s: Session, id: String) = account.authorized(s, true) { api.profile(s, id) }

    suspend fun assets(s: Session, id: String) = account.authorized(s, true) { api.assets(s, id) }

    suspend fun eventTypes(s: Session) = account.authorized(s, true) { api.eventTypes(s) }

    suspend fun closures(s: Session, id: String, page: Int) =
        account.authorized(s, true) {
            val query =
                PageQuery(page).parameters() + ("fromAt" to java.time.Instant.now().toString())
            api.closures(s, id, query)
        }

    suspend fun photos(s: Session, id: String, forBooking: Boolean) =
        account.authorized(s, true) {
            if (forBooking) api.bookingImages(s, id) else api.images(s, id)
        }

    suspend fun photo(
        s: Session,
        id: String,
        image: Photo,
        forBooking: Boolean,
        thumbnail: Boolean = false,
    ): ApiResult<Bitmap> =
        withContext(Dispatchers.IO) {
            account.authorized(s, true) {
                val body =
                    if (forBooking) api.bookingImage(s, id, image.id)
                    else api.image(s, id, image.id)
                body.use {
                    val maxBytes = 12 * 1024 * 1024
                    if (image.byteSize !in 1..maxBytes.toLong() || it.contentLength() > maxBytes)
                        throw IOException("Image too large")
                    val source = it.source()
                    if (source.request(maxBytes.toLong() + 1)) throw IOException("Image too large")
                    val bytes = source.readByteArray()
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    if (options.outWidth < 1 || options.outHeight < 1)
                        throw IOException("Invalid image")
                    var sample = 1
                    val maxEdge = if (thumbnail) 384 else 1600
                    while (maxOf(options.outWidth, options.outHeight) / sample > maxEdge) sample *= 2
                    options.inSampleSize = sample
                    options.inJustDecodeBounds = false
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        ?: throw IOException("Cannot decode image")
                }
            }
        }

    suspend fun events(
        s: Session,
        range: TimeRange,
        room: String?,
        cursor: String?,
        filter: CalendarFilter = CalendarFilter(),
    ) =
        account.authorized(s, true) {
            val query =
                mutableMapOf("startAt" to range.startAt, "endAt" to range.endAt, "limit" to "50")
            (room ?: filter.room?.id)?.let { query["resourceId"] = it }
            if (room == null && filter.room == null)
                filter.locationId?.let { query["locationId"] = it }
            filter.typeId?.let { query["typeId"] = it }
            filter.status?.let { query["status"] = it }
            cursor?.let { query["cursor"] = it }
            api.events(s, query)
        }

    suspend fun slots(s: Session, room: String, date: String) =
        account.authorized(s, true) { api.slots(s, room, date).slots }

    suspend fun check(s: Session, room: String, range: TimeRange) =
        account.authorized(s, true) { api.check(s, ConflictInput(listOf(RoomSlot(room, range)))) }

    suspend fun alternatives(s: Session, room: String, range: TimeRange) =
        account.authorized(s, true) {
            api.alternatives(s, SlotRequest(room, range.startAt, range.endAt))
        }
}
