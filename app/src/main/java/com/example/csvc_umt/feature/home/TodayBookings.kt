package com.example.csvc_umt.feature.home

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.csvc_umt.R
import com.example.csvc_umt.core.network.ApiResult
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.requests.BookingRow
import com.example.csvc_umt.feature.requests.data.*
import com.example.csvc_umt.feature.rooms.campusZone
import java.time.LocalDate

@Composable
internal fun TodayBookings(
    repository: BookingRepository,
    session: Session,
    userId: String,
    onBooking: (String) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var upcoming by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var result by
        remember(session, userId, page, upcoming) { mutableStateOf<ApiResult<BookingPage>?>(null) }
    LaunchedEffect(lifecycle, session, userId, page, reload, upcoming) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            result = null
            result =
                if (upcoming)
                    repository.list(
                        session,
                        userId,
