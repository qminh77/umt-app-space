package com.example.csvc_umt.feature.home

import android.view.LayoutInflater
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.csvc_umt.R
import com.example.csvc_umt.app.AccessStatus
import com.example.csvc_umt.app.AppState
import com.example.csvc_umt.core.navigation.Destination
import com.example.csvc_umt.core.ui.*

@Composable
fun HomeScreen(
    state: AppState,
    destinations: List<Destination>,
    onOpen: (Destination) -> Unit,
    onRetry: () -> Unit,
    inboxUnread: Int = 0,
    today: @Composable () -> Unit = {},
) {
    val canFindRoom = Destination.ROOMS in destinations
    val canSignIn = state.status == AccessStatus.SIGNED_OUT
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { LayoutInflater.from(it).inflate(R.layout.home_intro, null, false) },
        )
        if (Destination.INBOX in destinations) {
            ListRow(onClick = { onOpen(Destination.INBOX) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LeadingIcon(R.drawable.ic_inbox)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(stringResource(R.string.inbox_title), style = MaterialTheme.typography.titleMedium)
                        if (inboxUnread > 0) SupportingText(stringResource(R.string.inbox_unread_count, inboxUnread))
                    }
                    UiIcon(R.drawable.ic_arrow)
                }
            }
        }
        when {
            canFindRoom -> PrimaryAction(stringResource(R.string.ui_home_find)) {
                onOpen(Destination.ROOMS)
            }
            canSignIn -> PrimaryAction(stringResource(R.string.auth_sign_in)) {
                onOpen(Destination.ACCOUNT)
            }
        }
        if (state.status != AccessStatus.READY && !canSignIn) {
            ContentGroup { StatePanel(state, onRetry) }
        }
        today()
        if (Destination.REQUESTS in destinations) {
            ListRow(onClick = { onOpen(Destination.REQUESTS) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LeadingIcon(R.drawable.ic_requests)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            stringResource(R.string.request_mine),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    UiIcon(R.drawable.ic_arrow)
                }
            }
        }
    }
}
