package com.example.csvc_umt.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Environment values are validated before creating any HTTP client. */
class ApiConfig private constructor(val baseUrl: HttpUrl) {
    companion object {
        fun parse(value: String): ApiConfig? {
            val url = value.trim().toHttpUrlOrNull() ?: return null
            if (url.scheme != "https" && url.scheme != "http") return null
            if (url.scheme == "http" && !isLocalHost(url.host)) return null
            if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
            if (url.query != null || url.fragment != null) return null
            if (url.encodedPath !in setOf("/api/v1", "/api/v1/")) return null
            return ApiConfig(url.newBuilder().encodedPath("/api/v1/").build())
        }

        private fun isLocalHost(host: String): Boolean {
            return host == "10.0.2.2" ||
                host == "localhost" ||
                host == "127.0.0.1" ||
                host.startsWith("192.168.") ||
                host.startsWith("10.") ||
                host.startsWith("172.")
        }
    }
}
