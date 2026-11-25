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

    suspend fun policy(s: Session, body: JsonObject) =
        account.authorized(s, true) { api.policy(s, body) }

    suspend fun create(s: Session, key: String, body: JsonObject) =
        account.authorized(s, false) { api.create(s, key, body) }

    suspend fun update(s: Session, id: String, body: JsonObject) =
        account.authorized(s, false) { api.update(s, id, body) }

    suspend fun submit(s: Session, id: String, version: Version) =
        account.authorized(s, false) { api.submit(s, id, version) }

    suspend fun upload(s: Session, uri: Uri): ApiResult<Attachment> =
        withContext(Dispatchers.IO) {
            if (uri.scheme != ContentResolver.SCHEME_CONTENT)
                return@withContext ApiResult.Failure(ApiError.INVALID_REQUEST)
            val input =
                try {
                    val name =
                        resolver
                            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { if (it.moveToFirst()) it.getString(0) else null }
                            ?: return@withContext ApiResult.Failure(ApiError.INVALID_REQUEST)
                    val contentType = resolver.getType(uri) ?: "application/octet-stream"
                    val stream =
                        resolver.openInputStream(uri)
                            ?: return@withContext ApiResult.Failure(ApiError.INVALID_REQUEST)
                    val bytes =
                        stream.use { source ->
                            val output = ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) {
                                val count = source.read(buffer)
                                if (count < 0) break
                                // The DTO accepts at most 8,000,000 base64 characters.
                                if (output.size() + count > 6_000_000)
                                    return@withContext ApiResult.Failure(ApiError.INVALID_REQUEST)
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        }
                    if (bytes.isEmpty() || name.length !in 1..180)
                        return@withContext ApiResult.Failure(ApiError.INVALID_REQUEST)
                    Upload(name, contentType, Base64.encodeToString(bytes, Base64.NO_WRAP))
                } catch (_: SecurityException) {
                    return@withContext ApiResult.Failure(ApiError.FORBIDDEN)
                } catch (_: IOException) {
                    return@withContext ApiResult.Failure(ApiError.NETWORK)
                }
            account.authorized(s, false) { api.upload(s, input) }
        }
}
