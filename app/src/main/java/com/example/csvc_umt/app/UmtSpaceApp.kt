package com.example.csvc_umt.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.csvc_umt.R
import com.example.csvc_umt.core.navigation.Destination
import com.example.csvc_umt.core.ui.Appearance
import com.example.csvc_umt.core.ui.ScreenContent
import com.example.csvc_umt.feature.account.AccountScreen
import com.example.csvc_umt.feature.home.HomeScreen

@Composable
internal fun UmtSpaceApp(
    viewModel: AppViewModel,
    container: AppContainer,
    account: com.example.csvc_umt.feature.account.AccountViewModel,
    appearance: Appearance = Appearance.SYSTEM,
    setAppearance: (Appearance) -> Unit = {},
) {
    val loadedState by viewModel.state.collectAsStateWithLifecycle()
    val accountState by account.state.collectAsStateWithLifecycle()
    val session by container.sessions.session.collectAsStateWithLifecycle()
    // Never show a previous account's permissions while the collector catches up.
    val state =
        if (loadedState.generation == session.generation) loadedState
        else AppState(session.generation, AccessStatus.LOADING)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(session, lifecycle) {
        if (!session.isSignedIn) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            if (viewModel.state.value.status == AccessStatus.READY) viewModel.retry()
            while (true) {
                kotlinx.coroutines.delay(60_000)
                viewModel.retry()
            }
        }
    }
    androidx.compose.runtime.key(session.generation, state.permissions) {
        var requestedBooking by remember { mutableStateOf<String?>(null) }
        UmtSpaceNavigation(
            state,
            { AccountScreen(state, account, viewModel::retry, appearance, setAppearance) },
            roomsContent = { open ->
                BookingTab(
                    true,
                    state,
                    container,
                    session,
                    account,
                    showBooking =
                        if (state.permissions.hasAny("booking.view"))
                            ({
                                requestedBooking = it
                                open(Destination.REQUESTS)
                            })
                        else null,
                )
            },
            requestsContent = { open ->
                BookingTab(
                    false,
                    state,
                    container,
                    session,
                    account,
                    requestedBooking = requestedBooking,
                    consumedBooking = { requestedBooking = null },
                    findRoom =
                        if (
                            Destination.ROOMS.isAvailable(true, state.permissions) &&
                                state.permissions.hasAny("booking.create")
                        )
                            ({ open(Destination.ROOMS) })
                        else null,
                )
            },
            operationsContent = { open ->
                val model = androidx.lifecycle.viewmodel.compose.viewModel<com.example.csvc_umt.feature.requests.OpeningViewModel> {
                    com.example.csvc_umt.feature.requests.OpeningViewModel(
                        requireNotNull(container.bookings).openings, session, state.permissions,
                        standalone = true,
                    )
                }
                val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
                LaunchedEffect(model, lifecycle) {
                    lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                        model.observe()
                    }
                }
                val operations by model.state.collectAsStateWithLifecycle()
                com.example.csvc_umt.feature.requests.OpeningScreen(operations, model) { id ->
                    requestedBooking = id
                    open(Destination.REQUESTS)
                }
            },
            today = { open ->
                val user = accountState.profile
                if (
                    state.status == AccessStatus.READY &&
                        state.permissions.hasAny("booking.view") &&
                        user != null &&
                        accountState.generation == session.generation
                ) {
                    com.example.csvc_umt.feature.home.TodayBookings(
                        requireNotNull(container.bookings),
                        session,
                        user.id,
                        onBooking = { id ->
                            requestedBooking = id
                            open(Destination.REQUESTS)
                        },
                    )
                }
            },
            onRetry = viewModel::retry,
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun UmtSpaceNavigation(
    state: AppState,
    accountContent: @Composable () -> Unit,
    roomsContent: @Composable ((Destination) -> Unit) -> Unit,
    requestsContent: @Composable ((Destination) -> Unit) -> Unit,
    operationsContent: @Composable ((Destination) -> Unit) -> Unit = {},
    today: @Composable ((Destination) -> Unit) -> Unit = {},
    onRetry: () -> Unit,
) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val destinations =
        Destination.entries.filter {
            it.isAvailable(state.status == AccessStatus.READY, state.permissions)
        }
    val open: (Destination) -> Unit = { destination ->
        if (destination in destinations) {
            navController.navigate(destination.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    LaunchedEffect(route, destinations) {
        if (route != null && destinations.none { it.route == route }) {
            navController.navigate(Destination.HOME.route) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (!WindowInsets.isImeVisible)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                ) {
                    for (destination in destinations) {
                        NavigationBarItem(
                            modifier = Modifier.testTag("nav_${destination.route}"),
                            selected = route == destination.route,
                            colors =
                                NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                ),
                            onClick = { open(destination) },
                            icon = {
                                Icon(painterResource(destination.icon()), contentDescription = null)
                            },
                            label = {
                                Text(
                                    stringResource(
                                        if (destination == Destination.REQUESTS)
                                            R.string.ui_nav_bookings
                                        else destination.title
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                        )
                    }
                }
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            NavHost(
                navController,
                startDestination = Destination.HOME.route,
                modifier = Modifier.widthIn(max = 740.dp).fillMaxSize(),
            ) {
                composable(Destination.HOME.route) {
                    HomeScreen(state, destinations, open, onRetry) { today(open) }
                }
                composable(Destination.ACCOUNT.route) { accountContent() }
                composable(Destination.ROOMS.route) {
                    GuardedScreen(Destination.ROOMS in destinations) { roomsContent(open) }
                }
                composable(Destination.OPERATIONS.route) {
                    GuardedScreen(Destination.OPERATIONS in destinations) { operationsContent(open) }
                }
                composable(Destination.REQUESTS.route) {
                    GuardedScreen(Destination.REQUESTS in destinations) { requestsContent(open) }
                }
            }
        }
    }
}

@Composable
private fun GuardedScreen(available: Boolean, content: @Composable () -> Unit) {
    if (available) content()
    else {
        ScreenContent(
            stringResource(R.string.access_denied_title),
            stringResource(R.string.error_forbidden),
        ) {}
    }
}

private fun Destination.icon(): Int =
    when (this) {
        Destination.HOME -> R.drawable.ic_home
        Destination.ROOMS -> R.drawable.ic_rooms
        Destination.REQUESTS -> R.drawable.ic_requests
        Destination.OPERATIONS -> R.drawable.ic_operations
        Destination.ACCOUNT -> R.drawable.ic_account
    }
