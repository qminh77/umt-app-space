package com.example.csvc_umt.feature.notifications

import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.feature.notifications.data.InboxNotice
import java.net.URI
import java.net.URLDecoder
import kotlinx.serialization.json.JsonPrimitive

internal const val VIEW_NOTIFICATIONS = "notification.view"
internal const val READ_NOTIFICATIONS = "notification.markRead"

private val recordId = Regex("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}", RegexOption.IGNORE_CASE)

internal fun InboxNotice.canView(policy: PermissionPolicy): Boolean =
    !unavailable && recordId.matches(id) && policy.canActOnTarget(VIEW_NOTIFICATIONS, allowedActions)

internal fun InboxNotice.canRead(policy: PermissionPolicy): Boolean =
    readAt == null && recordId.matches(id) && policy.canActOnTarget(READ_NOTIFICATIONS, allowedActions)

internal fun InboxNotice.payloadText(key: String): String? =
    (payload?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }

internal sealed interface NoticeDestination {
    data class Booking(val id: String) : NoticeDestination
    data class Room(val id: String) : NoticeDestination
    data object Calendar : NoticeDestination
}

internal fun InboxNotice.destination(policy: PermissionPolicy): NoticeDestination? {
    if (!canView(policy)) return null
    val booking = payloadText("bookingId")?.takeIf(recordId::matches)
    if (booking != null) return NoticeDestination.Booking(booking).takeIf { policy.hasAny("booking.view") }
    val resource = payloadText("resourceId")?.takeIf(recordId::matches)
    if (resource != null) return NoticeDestination.Room(resource).takeIf { policy.hasAny("resource.view") }
    if (payloadText("eventId")?.let(recordId::matches) == true)
        return NoticeDestination.Calendar.takeIf { policy.hasAny("calendar.view") }

    // Resolve approved relative routes only. The app never loads the URL itself.
    val value = payloadText("actionUrl") ?: return null
    if (!value.startsWith('/') || value.startsWith("//")) return null
    val url = runCatching { URI(value) }.getOrNull() ?: return null
    if (url.rawAuthority != null || url.rawFragment != null) return null
    if (url.rawPath == "/calendar") return NoticeDestination.Calendar.takeIf { policy.hasAny("calendar.view") }
    if (url.rawPath !in setOf("/booking/my", "/booking/center") || !policy.hasAny("booking.view")) return null
    return runCatching {
        url.rawQuery.orEmpty().split('&')
            .firstOrNull { it.substringBefore('=') == "bookingId" }
            ?.substringAfter('=', "")
            ?.let { URLDecoder.decode(it, Charsets.UTF_8.name()) }
            ?.takeIf(recordId::matches)
            ?.let { NoticeDestination.Booking(it) }
    }.getOrNull()
}
