package com.example.csvc_umt.feature.account.data

import com.example.csvc_umt.core.session.LogoutToken
import com.example.csvc_umt.core.session.Session
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Tag

internal interface AccountApi {
    @POST("auth/mobile/login") suspend fun login(@Body credentials: Credentials): Tokens

    @POST("auth/mobile/refresh") suspend fun refresh(@Body body: RefreshBody): Tokens

    @GET("auth/me") suspend fun profile(@Tag session: Session): AccountProfile

    @GET("auth/permissions") suspend fun permissions(@Tag session: Session): PermissionsDto

    @POST("auth/logout") suspend fun logout(@Tag token: LogoutToken)

    @POST("auth/password")
    suspend fun changePassword(@Tag session: Session, @Body body: PasswordChange)
}

@Serializable internal class Credentials(val login: String, val password: String)

@Serializable internal class RefreshBody(val refreshToken: String)

@Serializable internal class Tokens(val accessToken: String, val refreshToken: String)

@Serializable internal class PasswordChange(val currentPassword: String, val newPassword: String)

@Serializable
internal data class PermissionsDto(
    val actions: List<String>,
    val authorizationFingerprint: String? = null,
)

@Serializable
data class AccountProfile(
    val id: String,
    val username: String,
    val name: String,
    val email: String? = null,
    val allowedActions: List<String> = emptyList(),
)
