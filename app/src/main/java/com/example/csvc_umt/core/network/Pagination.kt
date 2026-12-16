package com.example.csvc_umt.core.network

/** Query for endpoints that explicitly accept PaginationQueryDto. */
data class PageQuery(val page: Int = 1, val limit: Int = 20) {
    init {
        require(page in 1..100_000) { "Invalid page" }
        require(limit in 1..100) { "Invalid page size" }
    }

    fun parameters(): Map<String, String> =
        mapOf("page" to page.toString(), "limit" to limit.toString())
}

// Calendar/custody cursor responses need their own feature DTOs.
// Do not parse them as page/limit responses or fetch all pages automatically.
