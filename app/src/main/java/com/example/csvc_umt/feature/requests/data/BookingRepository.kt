package com.example.csvc_umt.feature.requests.data

import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.account.data.AccountRepository

internal enum class BookingPeriod {
    ALL,
    UPCOMING,
    PAST,
}

internal class BookingRepository(
    private val api: BookingApi,
    private val account: AccountRepository,
) {
    suspend fun list(
        session: Session,
        userId: String,
        queue: Boolean,
        search: String,
        page: Int,
        status: String? = null,
        day: java.time.LocalDate? = null,
        attention: Boolean = false,
        period: BookingPeriod = BookingPeriod.ALL,
    ) =
        account.authorized(session, true) {
            val query = PageQuery(page).parameters().toMutableMap()
            if (!queue) query["requesterId"] = userId
            else if (attention) query["attention"] = "true" else query["status"] = "SUBMITTED"
            if (search.isNotBlank()) query["search"] = search.trim()
