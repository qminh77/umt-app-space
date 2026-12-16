package com.example.csvc_umt.core.network

import com.example.csvc_umt.core.session.LogoutToken
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.core.session.SessionStore
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

internal val apiJson = Json { ignoreUnknownKeys = true }

internal fun createHttpClient(baseUrl: HttpUrl, sessions: SessionStore): OkHttpClient {
    return OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        // A timeout on a write must never silently submit the action again.
        .retryOnConnectionFailure(false)
        .addInterceptor { chain ->
            val request = chain.request()
            val target = request.url
            val sameOrigin =
                target.scheme == baseUrl.scheme &&
                    target.host == baseUrl.host &&
                    target.port == baseUrl.port
            if (!sameOrigin || !target.encodedPath.startsWith(baseUrl.encodedPath)) {
                throw IOException("Request outside API boundary")
            }
            val session = request.tag(Session::class.java)
            if (session != null && (!session.isSignedIn || !sessions.isCurrent(session))) {
                throw IOException("Session changed or signed out")
            }
            val logout = request.tag(LogoutToken::class.java)
            if (
                logout != null &&
                    (session != null ||
                        request.method != "POST" ||
                        target != baseUrl.resolve("auth/logout"))
            )
                throw IOException("Invalid revocation target")
            val builder =
                request
                    .newBuilder()
                    .removeHeader("Authorization")
                    .header("Accept", request.header("Accept") ?: "application/json")
                    .header("Accept-Language", java.util.Locale.getDefault().toLanguageTag())
            val token = session?.accessToken ?: logout?.value
            if (token != null) builder.header("Authorization", "Bearer $token")
            val response = chain.proceed(builder.build())
            if (session != null && !sessions.isCurrent(session)) {
                response.close()
                throw IOException("Session changed")
            }
            // No HTTP cache, disk cookie jar, or logging interceptor.
            response
        }
        .build()
}

internal fun createRetrofit(baseUrl: HttpUrl, client: OkHttpClient): Retrofit {
    return Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(apiJson.asConverterFactory("application/json".toMediaType()))
        .build()
}
