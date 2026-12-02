package com.example.csvc_umt.feature.notifications.data

import com.example.csvc_umt.core.session.Session
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

@Serializable
internal data class InboxNotice(
    val id: String,
    val subject: String? = null,
    val payload: JsonObject? = null,
    val readAt: String? = null,
    val createdAt: String? = null,
    val allowedActions: List<String> = emptyList(),
    val unavailable: Boolean = false,
)

@Serializable
internal data class InboxPage(
    val items: List<InboxNotice>,
    val unread: Int,
    val totalPages: Int,
)

@Serializable
internal data class ReadNotice(val id: String, val readAt: String)

@Serializable
internal data class ReadAllNotices(val updated: Int)

internal interface NotificationApi {
    @GET("notifications")
    suspend fun list(
        @Tag session: Session,
        @Query("unreadOnly") unreadOnly: Boolean,
        @Query("page") page: Int,
        @Query("limit") limit: Int,
    ): InboxPage

    @PATCH("notifications/{id}/read")
    suspend fun read(@Tag session: Session, @Path("id") id: String): ReadNotice

    @POST("notifications/read-all")
    suspend fun readAll(@Tag session: Session): ReadAllNotices
}
