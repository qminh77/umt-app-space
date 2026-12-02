package com.example.csvc_umt.core.navigation

import androidx.annotation.StringRes
import com.example.csvc_umt.R
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.feature.notifications.READ_NOTIFICATIONS
import com.example.csvc_umt.feature.notifications.VIEW_NOTIFICATIONS

enum class Destination(val route: String, @param:StringRes val title: Int) {
    HOME("home", R.string.nav_home),
    ROOMS("rooms", R.string.nav_rooms),
    REQUESTS("requests", R.string.nav_requests),
    OPERATIONS("operations", R.string.nav_operations),
    INBOX("inbox", R.string.inbox_title),
    ACCOUNT("account", R.string.nav_account);

    fun isAvailable(signedIn: Boolean, permissions: PermissionPolicy): Boolean =
        when (this) {
            HOME,
            ACCOUNT -> true
            ROOMS ->
                signedIn &&
                    permissions.hasAny(
                        "resource.view",
                        "calendar.view",
                        "location.view",
                        "booking.create",
                    )
            OPERATIONS -> signedIn && permissions.hasAll("booking.view", "booking.openRoom")
            INBOX -> signedIn && permissions.hasAny(VIEW_NOTIFICATIONS, READ_NOTIFICATIONS)
            REQUESTS -> signedIn && permissions.hasAny("booking.view")
        }
}
