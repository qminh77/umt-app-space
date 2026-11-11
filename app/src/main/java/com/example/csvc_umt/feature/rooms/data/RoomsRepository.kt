package com.example.csvc_umt.feature.rooms.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.account.data.AccountRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
            val query = PageQuery(page).parameters().toMutableMap()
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
                if (filter.equipment.isNotBlank()) query["featureKeyword"] = filter.equipment.trim()
                val result = api.available(s, query)
                RoomPage(result.resources, result.totalPages)
            }
        }

    suspend fun locations(s: Session) = account.authorized(s, true) { api.locations(s) }

    suspend fun types(s: Session) = account.authorized(s, true) { api.types(s) }

    suspend fun assets(s: Session, id: String) = account.authorized(s, true) { api.assets(s, id) }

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
    ): ApiResult<Bitmap> =
        withContext(Dispatchers.IO) {
            account.authorized(s, true) {
                val body =
}
