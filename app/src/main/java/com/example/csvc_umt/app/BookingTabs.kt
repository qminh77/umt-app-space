package com.example.csvc_umt.app

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.example.csvc_umt.R
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.account.AccountViewModel
import com.example.csvc_umt.feature.changes.*
import com.example.csvc_umt.feature.requests.*
import com.example.csvc_umt.feature.notifications.NoticeDestination
import com.example.csvc_umt.feature.requests.data.Booking
import com.example.csvc_umt.feature.requests.data.canOpenRooms
import com.example.csvc_umt.feature.reservation.*
import com.example.csvc_umt.feature.rooms.*
import com.example.csvc_umt.feature.rooms.data.*

internal class EditorNavigation : ViewModel() {
    var changeBooking: Booking? = null
    var target: EditorTarget? = null
    var refreshBookings by mutableIntStateOf(0)
}

/** The editor has its own navigation entry so leaving it clears the form and its ViewModel. */
@Composable
internal fun BookingTab(
    roomsTab: Boolean,
    state: AppState,
    container: AppContainer,
    session: Session,
    account: AccountViewModel,
    requestedBooking: String? = null,
    consumedBooking: () -> Unit = {},
    showBooking: ((String) -> Unit)? = null,
    findRoom: (() -> Unit)? = null,
    requestedRoomDestination: NoticeDestination? = null,
    consumeRoomDestination: () -> Unit = {},
) {
    val accountState by account.state.collectAsStateWithLifecycle()
    val user = accountState.profile
    if (user == null || accountState.generation != session.generation) {
        ScreenContent(stringResource(R.string.nav_account), "") {
            val error = accountState.error
            if (error == null) CircularProgressIndicator()
            else FailurePanel(error, account::retryProfile)
        }
        return
    }
    val navigation: EditorNavigation = viewModel()
    val nav = rememberNavController()
    val rooms = requireNotNull(container.rooms)
    val openEditor: (EditorTarget) -> Unit = { target ->
        navigation.target = target
        nav.navigate("reservation") { launchSingleTop = true }
    }
    NavHost(nav, startDestination = "browse") {
        composable("browse") {
            if (roomsTab) {
                val model: RoomsViewModel = viewModel {
                    RoomsViewModel(rooms, session, state.permissions)
                }
                LaunchedEffect(requestedRoomDestination) {
                    when (val target = requestedRoomDestination) {
                        is NoticeDestination.Room -> if (state.permissions.hasAny("resource.view")) model.open(Room(target.id))
                        NoticeDestination.Calendar -> model.calendar(null)
                        else -> Unit
                    }
                    if (requestedRoomDestination != null) consumeRoomDestination()
                }
                RoomsScreen(model, showBooking) { room, range ->
                    openEditor(EditorTarget(room, range))
                }
            } else {
                val model: RequestsViewModel = viewModel {
                    RequestsViewModel(
                        requireNotNull(container.bookings),
                        session,
                        user.id,
                        state.permissions,
                    )
                }
                LaunchedEffect(navigation.refreshBookings) {
                    if (navigation.refreshBookings != 0)
                        model.state.value.detailId?.let(model::open) ?: model.list()
                }
                LaunchedEffect(requestedBooking) {
                    if (requestedBooking != null) {
                        model.open(requestedBooking)
                        consumedBooking()
                    }
                }
                val openingModel: OpeningViewModel? = if (state.permissions.canOpenRooms()) {
                    viewModel<OpeningViewModel> {
                        OpeningViewModel(requireNotNull(container.bookings).openings, session, state.permissions)
                    }
                } else null
                RequestsScreen(
                    model,
                    openingModel,
                    state.permissions.hasAny("booking.approve"),
                    findRoom = findRoom,
                    changes = { booking ->
                        navigation.changeBooking = booking
                        nav.navigate("changes")
                    },
                ) { booking ->
                    openEditor(
                        EditorTarget(
                            Room(booking.resourceId, booking.resourceName),
                            TimeRange(booking.startAt, booking.endAt),
                            booking,
                        )
                    )
                }
            }
        }
        composable("changes") {
            val booking = navigation.changeBooking
            if (booking == null || !state.permissions.hasAny("booking.view")) {
                LaunchedEffect(Unit) { nav.popBackStack() }
            } else {
                val model: ChangeViewModel = viewModel {
                    ChangeViewModel(
                        requireNotNull(container.changes),
                        requireNotNull(container.bookings),
                        requireNotNull(container.reservations),
                        session,
                        booking,
                        user.id,
                        state.permissions,
                    )
                }
                ChangeScreen(model) {
                    navigation.refreshBookings++
                    nav.popBackStack()
                }
            }
        }
        composable("reservation") {
            val target = navigation.target
            val required = if (target?.booking == null) "booking.create" else "booking.edit"
            if (target == null || !state.permissions.hasAny(required)) {
                LaunchedEffect(Unit) { nav.popBackStack() }
            } else {
                val editor: ReservationViewModel = viewModel {
                    ReservationViewModel(
                        requireNotNull(container.reservations),
                        rooms,
                        session,
                        target,
                    )
                }
                ReservationScreen(
                    editor,
                    user,
                    openReceipt =
                        showBooking?.let { open ->
                            { id ->
                                nav.popBackStack()
                                open(id)
                            }
                        },
                ) {
                    if (editor.state.value.receipt != null) navigation.refreshBookings++
                    nav.popBackStack()
                }
            }
        }
    }
}
