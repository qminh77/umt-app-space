package com.example.csvc_umt.core.navigation

import androidx.annotation.StringRes
import com.example.csvc_umt.R
import com.example.csvc_umt.core.permission.PermissionPolicy

enum class Destination(val route: String, @param:StringRes val title: Int) {
    HOME("home", R.string.nav_home),
    ROOMS("rooms", R.string.nav_rooms),
    REQUESTS("requests", R.string.nav_requests),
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
            REQUESTS -> signedIn && permissions.hasAny("booking.view")
        }
}
