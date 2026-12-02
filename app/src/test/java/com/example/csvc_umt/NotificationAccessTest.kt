package com.example.csvc_umt

import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.feature.notifications.*
import com.example.csvc_umt.feature.notifications.data.InboxNotice
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class NotificationAccessTest {
    private val id = "7a5a8d22-f5a1-43f0-9b17-f0d143068c07"
    private val policy = PermissionPolicy(listOf(VIEW_NOTIFICATIONS, READ_NOTIFICATIONS, "booking.view"))
    private val notice = InboxNotice(id, allowedActions = listOf(VIEW_NOTIFICATIONS, READ_NOTIFICATIONS))

    @Test
    fun viewAndMarkRequireTheirOwnRecordActions() {
        val readOnly = notice.copy(allowedActions = listOf(READ_NOTIFICATIONS))
        assertFalse(readOnly.canView(policy))
        assertTrue(readOnly.canRead(policy))
        assertFalse(notice.copy(unavailable = true).canView(policy))
        assertFalse(notice.copy(readAt = "2026-12-16T11:00:00Z").canRead(policy))
    }

    @Test
    fun serverLinksAreMappedToAuthorizedNativeRoutesOnly() {
        val link = "/booking/my?bookingId=$id"
        fun item(value: String) = notice.copy(payload = buildJsonObject { put("actionUrl", value) })
        assertEquals(NoticeDestination.Booking(id), item(link).destination(policy))
        assertNull(item(link).destination(PermissionPolicy(listOf(VIEW_NOTIFICATIONS))))
        assertNull(item(link).copy(unavailable = true).destination(policy))
        assertNull(item("https://example.test$link").destination(policy))
        assertNull(item("//example.test$link").destination(policy))
        assertNull(item("/booking/my?bookingId=invalid").destination(policy))
    }
}
