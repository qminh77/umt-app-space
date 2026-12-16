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
    suspend fun locations(s: Session) = account.authorized(s, true) { api.locations(s) }

    suspend fun types(s: Session) = account.authorized(s, true) { api.types(s) }

}
