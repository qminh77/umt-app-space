package com.example.csvc_umt

import com.example.csvc_umt.core.navigation.Destination
import com.example.csvc_umt.core.network.ApiConfig
import com.example.csvc_umt.core.network.PageQuery
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.SessionStore
import org.junit.Assert.*
import org.junit.Test

class FoundationTest {
    @Test
    fun baseUrlMustBeHttpsApiRootWithoutCredentials() {
        assertNotNull(ApiConfig.parse("https://api.example.org/api/v1/"))
        for (url in
            listOf(
                "",
                "http://api.example.org/api/v1/",
                "https://api.example.org/",
                "https://api.example.org/api/v1/?token=secret",
                "https://user:secret@api.example.org/api/v1/",
                "https://api.example.org/api/v1/#fragment",
            )) {
            assertNull(ApiConfig.parse(url))
        }
    }

    @Test
    fun paginationHasServerBounds() {
        assertEquals(mapOf("page" to "1", "limit" to "20"), PageQuery().parameters())
        assertThrows(IllegalArgumentException::class.java) { PageQuery(page = 0) }
        assertThrows(IllegalArgumentException::class.java) { PageQuery(limit = 101) }
    }

    @Test
    fun candidatesDoNotGrantTargetActions() {
        val policy = PermissionPolicy(listOf("booking.view", "booking.approve"))
        assertTrue(policy.hasAny("resource.view", "booking.view"))
        assertFalse(policy.hasAll("booking.view", "resource.view"))
        assertFalse(policy.hasAll())
        assertFalse(policy.canActOnTarget("booking.approve", emptyList()))
        assertTrue(policy.canActOnTarget("booking.approve", listOf("booking.approve")))
        assertFalse(policy.canActOnTarget("booking.reject", listOf("booking.approve")))
    }

    @Test
    fun privateNavigationRequiresSessionAndCurrentGrants() {
        val policy = PermissionPolicy(listOf("resource.view", "booking.view"))
        assertFalse(Destination.ROOMS.isAvailable(false, policy))
        assertFalse(Destination.REQUESTS.isAvailable(true, PermissionPolicy()))
        assertTrue(Destination.ROOMS.isAvailable(true, policy))
        assertTrue(Destination.REQUESTS.isAvailable(true, policy))
        assertTrue(Destination.ACCOUNT.isAvailable(false, PermissionPolicy()))
    }

    @Test
    fun staleSessionCannotClearNewSessionOrExposeToken() {
        val store = SessionStore()
        store.begin("first-secret")
        val first = store.session.value
        store.begin("second-secret")
        store.clear(first)
        assertTrue(store.session.value.isSignedIn)
        assertFalse(store.isCurrent(first))
        assertFalse(store.session.value.toString().contains("secret"))
        store.clear()
        assertFalse(store.session.value.isSignedIn)
    }
}
