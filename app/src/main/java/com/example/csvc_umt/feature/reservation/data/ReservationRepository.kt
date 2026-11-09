package com.example.csvc_umt.feature.reservation.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.account.data.AccountRepository
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal class ReservationRepository(
    private val api: ReservationApi,
    private val account: AccountRepository,
    private val resolver: ContentResolver,
) {
    suspend fun purposes(s: Session, bookingId: String?) =
        account.authorized(s, true) {
            if (bookingId != null) listOf(api.purposeFor(s, bookingId))
            else api.purposes(s).filter { "WEB" in it.settings.allowedChannels }
        }

    suspend fun organizations(s: Session) =
        account.authorized(s, true) { api.organizations(s).filter { it.status == "ACTIVE" } }

