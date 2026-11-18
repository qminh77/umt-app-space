package com.example.csvc_umt.ui

import androidx.annotation.IdRes
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import com.example.csvc_umt.R

/** UI preview destinations. No API, permission evaluation, or business state. */
enum class UiScreen(val route: String, @param:LayoutRes val layout: Int, @param:IdRes val tab: Int?, @param:StringRes val title: Int) {
    HOME("home", R.layout.screen_home, R.id.nav_home, R.string.screen_home_title),
    LOGIN("login", R.layout.screen_login, null, R.string.screen_login_title),
    ROOMS("rooms", R.layout.screen_rooms, R.id.nav_rooms, R.string.screen_rooms_title),
    ROOM_FILTERS("room_filters", R.layout.screen_room_filters, R.id.nav_rooms, R.string.screen_room_filters_title),
    ROOM_RESULTS("room_results", R.layout.screen_room_results, R.id.nav_rooms, R.string.screen_room_results_title),
    ROOM_DETAIL("room_detail", R.layout.screen_room_detail, R.id.nav_rooms, R.string.screen_room_detail_title),
    ROOM_GALLERY("room_gallery", R.layout.screen_room_gallery, R.id.nav_rooms, R.string.screen_room_gallery_title),
    CALENDAR("calendar", R.layout.screen_calendar, R.id.nav_rooms, R.string.screen_calendar_title),
    CALENDAR_EVENT("calendar_event", R.layout.screen_calendar_event, R.id.nav_rooms, R.string.screen_calendar_event_title),
    AVAILABILITY("availability", R.layout.screen_availability, R.id.nav_rooms, R.string.screen_availability_title),
    BOOKING_FORM("booking_form", R.layout.screen_booking_form, R.id.nav_bookings, R.string.screen_booking_form_title),
    ATTACHMENT("attachment", R.layout.screen_attachment, R.id.nav_bookings, R.string.screen_attachment_title),
    BOOKING_REVIEW("booking_review", R.layout.screen_booking_review, R.id.nav_bookings, R.string.screen_booking_review_title),
    BOOKING_SUCCESS("booking_success", R.layout.screen_booking_success, R.id.nav_bookings, R.string.screen_booking_success_title),
    BOOKINGS("bookings", R.layout.screen_bookings, R.id.nav_bookings, R.string.screen_bookings_title),
    BOOKING_DETAIL("booking_detail", R.layout.screen_booking_detail, R.id.nav_bookings, R.string.screen_booking_detail_title),
    BOOKING_DETAIL_PENDING("booking_detail_pending", R.layout.screen_booking_detail_pending, R.id.nav_bookings, R.string.screen_booking_detail_pending_title),
    BOOKING_TIMELINE("booking_timeline", R.layout.screen_booking_timeline, R.id.nav_bookings, R.string.screen_booking_timeline_title),
    BOOKING_EDIT("booking_edit", R.layout.screen_booking_edit, R.id.nav_bookings, R.string.screen_booking_edit_title),
    BOOKING_CANCEL("booking_cancel", R.layout.screen_booking_cancel, R.id.nav_bookings, R.string.screen_booking_cancel_title),
    BOOKING_CANCELLED("booking_cancelled", R.layout.screen_booking_cancelled, R.id.nav_bookings, R.string.screen_booking_cancelled_title),
    BOOKING_CHANGE("booking_change", R.layout.screen_booking_change, R.id.nav_bookings, R.string.screen_booking_change_title),
    BOOKING_URGENT("booking_urgent", R.layout.screen_booking_urgent, R.id.nav_bookings, R.string.screen_booking_urgent_title),
    CHANGE_REVIEW("change_review", R.layout.screen_change_review, R.id.nav_bookings, R.string.screen_change_review_title),
    CHANGE_SUCCESS("change_success", R.layout.screen_change_success, R.id.nav_bookings, R.string.screen_change_success_title),
    RECURRENCE("recurrence", R.layout.screen_recurrence, R.id.nav_bookings, R.string.screen_recurrence_title),
    RECURRENCE_PREVIEW("recurrence_preview", R.layout.screen_recurrence_preview, R.id.nav_bookings, R.string.screen_recurrence_preview_title),
    APPROVALS("approvals", R.layout.screen_approvals, R.id.nav_bookings, R.string.screen_approvals_title),
    APPROVAL_DETAIL("approval_detail", R.layout.screen_approval_detail, R.id.nav_bookings, R.string.screen_approval_detail_title),
    APPROVAL_DECISION("approval_decision", R.layout.screen_approval_decision, R.id.nav_bookings, R.string.screen_approval_decision_title),
    APPROVAL_SUCCESS("approval_success", R.layout.screen_approval_success, R.id.nav_bookings, R.string.screen_approval_success_title),
    BULK_BOOKINGS("bulk_bookings", R.layout.screen_bulk_bookings, R.id.nav_bookings, R.string.screen_bulk_bookings_title),
    BULK_RESULT("bulk_result", R.layout.screen_bulk_result, R.id.nav_bookings, R.string.screen_bulk_result_title),
    ACCOUNT("account", R.layout.screen_account, R.id.nav_account, R.string.screen_account_title),
    PROFILE("profile", R.layout.screen_profile, R.id.nav_account, R.string.screen_profile_title),
    PASSWORD("password", R.layout.screen_password, R.id.nav_account, R.string.screen_password_title),
    PREFERENCES("preferences", R.layout.screen_preferences, R.id.nav_account, R.string.screen_preferences_title),
    STATE_LOADING("state_loading", R.layout.screen_state_loading, null, R.string.screen_state_loading_title),
    STATE_EMPTY("state_empty", R.layout.screen_state_empty, null, R.string.screen_state_empty_title),
    STATE_ERROR("state_error", R.layout.screen_state_error, null, R.string.screen_state_error_title),
    STATE_FORBIDDEN("state_forbidden", R.layout.screen_state_forbidden, null, R.string.screen_state_forbidden_title),
    STATE_EXPIRED("state_expired", R.layout.screen_state_expired, null, R.string.screen_state_expired_title),
    STATE_NOT_FOUND("state_not_found", R.layout.screen_state_not_found, null, R.string.screen_state_not_found_title),
    STATE_CONFLICT("state_conflict", R.layout.screen_state_conflict, R.id.nav_rooms, R.string.screen_state_conflict_title),
    STATE_VALIDATION("state_validation", R.layout.screen_state_validation, null, R.string.screen_state_validation_title),
    CALENDAR_MONTH("calendar_month", R.layout.screen_calendar_month, R.id.nav_rooms, R.string.screen_calendar_month_title),
    CALENDAR_WEEK("calendar_week", R.layout.screen_calendar_week, R.id.nav_rooms, R.string.screen_calendar_week_title),
    CALENDAR_LIST("calendar_list", R.layout.screen_calendar_list, R.id.nav_rooms, R.string.screen_calendar_list_title),
    CATALOG("catalog", R.layout.screen_catalog, R.id.nav_account, R.string.screen_catalog_title);

    companion object {
        fun fromRoute(route: String): UiScreen? = entries.firstOrNull { it.route == route }
    }
}
