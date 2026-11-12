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
