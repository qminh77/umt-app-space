package com.example.csvc_umt.app

import android.content.Context
import com.example.csvc_umt.BuildConfig
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.*
import com.example.csvc_umt.feature.account.data.*
import com.example.csvc_umt.feature.changes.data.*
import com.example.csvc_umt.feature.notifications.InboxAlerts
import com.example.csvc_umt.feature.notifications.data.NotificationApi
import com.example.csvc_umt.feature.notifications.data.NotificationRepository
import com.example.csvc_umt.feature.requests.data.BookingApi
import com.example.csvc_umt.feature.requests.data.BookingRepository
import com.example.csvc_umt.feature.reservation.data.*
import com.example.csvc_umt.feature.rooms.data.*

class AppContainer
internal constructor(
    context: Context,
    val sessions: SessionStore = SessionStore(),
    private val retrofit: retrofit2.Retrofit? =
        ApiConfig.parse(BuildConfig.API_BASE_URL)?.let {
            createRetrofit(it.baseUrl, createHttpClient(it.baseUrl, sessions))
        },
    tokens: RefreshTokenStore? = null,
) {
    internal val accounts =
        retrofit?.let {
            AccountRepository(
                it.create(AccountApi::class.java),
                sessions,
                tokens ?: KeystoreRefreshTokens(context, it.baseUrl().toString()),
            )
        }
    internal val inboxAlerts = InboxAlerts(context, sessions)
    internal val notifications = accounts?.let {
        NotificationRepository(requireNotNull(retrofit).create(NotificationApi::class.java), it)
    }
    internal val bookings =
        accounts?.let { account ->
            BookingRepository(requireNotNull(retrofit).create(BookingApi::class.java), account)
        }
    internal val rooms =
        accounts?.let { RoomsRepository(requireNotNull(retrofit).create(RoomsApi::class.java), it) }
    internal val reservations =
        accounts?.let {
            ReservationRepository(
                requireNotNull(retrofit).create(ReservationApi::class.java),
                it,
                context.contentResolver,
            )
        }
    internal val changes =
        accounts?.let {
            ChangeRepository(requireNotNull(retrofit).create(ChangeApi::class.java), it)
        }
}
