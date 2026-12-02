package com.example.csvc_umt.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.csvc_umt.R
import com.example.csvc_umt.app.AccessStatus
import com.example.csvc_umt.app.AppState
import com.example.csvc_umt.core.navigation.Destination
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.rooms.campusZone
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HomeScreen(
    state: AppState,
    destinations: List<Destination>,
    onOpen: (Destination) -> Unit,
    onRetry: () -> Unit,
    inboxUnread: Int = 0,
    today: @Composable () -> Unit = {},
) {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
    }
    val canFindRoom = Destination.ROOMS in destinations
    val canSignIn = state.status == AccessStatus.SIGNED_OUT
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.app_name),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
            )
            PageHeading(stringResource(R.string.ui_home_heading))
            SupportingText(formatter.format(LocalDate.now(campusZone)))
        }
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Image(
                painterResource(R.drawable.home_collaboration_room),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(156.dp),
            )
            Column(
                Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SectionHeading(stringResource(R.string.ui_home_spaces))
                SupportingText(stringResource(R.string.ui_home_intro))
                when {
                    canFindRoom ->
                        PrimaryAction(stringResource(R.string.ui_home_find), icon = R.drawable.ic_search) {
                            onOpen(Destination.ROOMS)
                        }
                    canSignIn ->
                        PrimaryAction(stringResource(R.string.auth_sign_in), icon = R.drawable.ic_account) {
                            onOpen(Destination.ACCOUNT)
                        }
                }
            }
        }
        if (Destination.INBOX in destinations) {
            DestinationCard(onClick = { onOpen(Destination.INBOX) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(R.drawable.ic_inbox)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(stringResource(R.string.inbox_title), style = MaterialTheme.typography.titleMedium)
                        if (inboxUnread > 0) SupportingText(stringResource(R.string.inbox_unread_count, inboxUnread))
                    }
                    UiIcon(R.drawable.ic_arrow)
                }
            }
        }
        if (state.status != AccessStatus.READY && !canSignIn) {
            PanelCard { StatePanel(state, onRetry) }
        }
        today()
        if (Destination.REQUESTS in destinations) {
            DestinationCard(onClick = { onOpen(Destination.REQUESTS) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(R.drawable.ic_requests)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            stringResource(R.string.request_mine),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        SupportingText(stringResource(R.string.ui_home_track))
                    }
                    UiIcon(R.drawable.ic_arrow)
                }
            }
        }
    }
}
