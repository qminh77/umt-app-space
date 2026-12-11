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
                        false,
                        "",
                        page,
                        period = BookingPeriod.UPCOMING,
                    )
                else
                    repository.list(
                        session,
                        userId,
                        false,
                        "",
                        page,
                        day = LocalDate.now(campusZone),
                    )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeading(stringResource(if (upcoming) R.string.ui_upcoming else R.string.home_today))
        TextButton({
            upcoming = !upcoming
            page = 1
        }) {
            Text(stringResource(if (upcoming) R.string.rooms_today else R.string.ui_upcoming))
        }
        when (val current = result) {
            null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is ApiResult.Failure -> FailurePanel(current.error) { reload++ }
            is ApiResult.Success -> {
                if (current.value.items.isEmpty()) {
                    EmptyPanel(
                        stringResource(
                            if (upcoming) R.string.request_empty else R.string.ui_today_empty
                        )
                    )
                }
                for (booking in current.value.items) BookingRow(booking) { onBooking(booking.id) }
                PageControls(page, current.value.totalPages, true) { page = it }
            }
        }
    }
}
