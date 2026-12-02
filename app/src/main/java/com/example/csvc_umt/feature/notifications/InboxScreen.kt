package com.example.csvc_umt.feature.notifications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.BackAction
import com.example.csvc_umt.core.ui.FailurePanel
import com.example.csvc_umt.core.ui.SupportingText
import com.example.csvc_umt.feature.notifications.data.InboxNotice
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.awaitCancellation

@Composable
internal fun InboxScreen(
    model: InboxModel,
    alerts: InboxAlerts,
    onBack: () -> Unit,
    openDestination: (NoticeDestination) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = state.items.firstOrNull { it.id == selectedId && it.canView(model.policy) }
    if (selected != null) {
        AlertDialog(
            onDismissRequest = { selectedId = null },
            title = { Text(selected.subject?.takeIf(String::isNotBlank) ?: stringResource(R.string.inbox_title)) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    val body = selected.payloadText("body") ?: selected.payloadText("message")
                    Text(body ?: stringResource(R.string.inbox_no_details))
                }
            },
            dismissButton = { TextButton(onClick = { selectedId = null }) { Text(stringResource(R.string.back)) } },
            confirmButton = {
                selected.destination(model.policy)?.let { target ->
                    TextButton(onClick = {
                        selectedId = null
                        if (selected.canRead(model.policy)) model.mark(selected)
                        openDestination(target)
                    }, enabled = !state.busy) {
                        Text(stringResource(when (target) {
                            is NoticeDestination.Booking -> R.string.inbox_open_booking
                            is NoticeDestination.Room -> R.string.inbox_open_room
                            NoticeDestination.Calendar -> R.string.inbox_open_calendar
                        }))
                    }
                }
            },
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(dimensionResource(R.dimen.screen_padding)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackAction(onBack)
                Text(stringResource(R.string.inbox_title), style = MaterialTheme.typography.headlineMedium)
            }
            SupportingText(stringResource(R.string.inbox_unread_count, state.unread))
        }
        if (model.policy.hasAny(VIEW_NOTIFICATIONS)) item { InboxAlertSettings(alerts) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!state.unreadOnly, { model.show(1, false) },
                    label = { Text(stringResource(R.string.inbox_all)) }, enabled = !state.busy)
                FilterChip(state.unreadOnly, { model.show(1, true) },
                    label = { Text(stringResource(R.string.inbox_unread)) }, enabled = !state.busy)
            }
            Row {
                TextButton(onClick = { model.show() }, enabled = !state.busy) {
                    Text(stringResource(R.string.inbox_refresh))
                }
                if (state.items.any { it.canRead(model.policy) }) {
                    TextButton(model::markAll, enabled = !state.busy) { Text(stringResource(R.string.inbox_read_all)) }
                }
            }
        }
        state.error?.let { error -> item { FailurePanel(error) { model.show() } } }
        if (state.loading) item { CircularProgressIndicator() }
        if (!state.loading && state.error == null && state.items.isEmpty()) {
            item { SupportingText(stringResource(if (state.unreadOnly) R.string.inbox_empty_unread else R.string.inbox_empty)) }
        }
        items(state.items, key = { it.id }) { item ->
            NoticeRow(
                item, item.canView(model.policy), item.canRead(model.policy), state.busy,
                onDetails = { selectedId = item.id },
                onRead = { model.mark(item) },
            )
        }
        if (state.pages > 1) item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton({ model.show(state.page - 1) }, enabled = state.page > 1 && !state.busy) {
                    Text(stringResource(R.string.inbox_previous))
                }
                SupportingText(stringResource(R.string.inbox_page, state.page, state.pages))
                TextButton({ model.show(state.page + 1) }, enabled = state.page < state.pages && !state.busy) {
                    Text(stringResource(R.string.inbox_next))
                }
            }
        }
    }
}

@Composable
private fun NoticeRow(item: InboxNotice, canView: Boolean, canRead: Boolean, busy: Boolean, onDetails: () -> Unit, onRead: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            if (canView) item.subject?.takeIf(String::isNotBlank) ?: stringResource(R.string.inbox_title)
            else stringResource(R.string.inbox_unavailable),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (item.readAt == null) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (canView) {
            val body = item.payloadText("body") ?: item.payloadText("message")
            if (body != null) Text(body, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            item.createdAt?.let { value ->
                val time = remember(value) {
                    runCatching {
                        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                            .withZone(ZoneId.systemDefault()).format(Instant.parse(value))
                    }.getOrNull()
                }
                if (time != null) SupportingText(time)
            }
        }
        if (item.readAt == null) SupportingText(stringResource(R.string.inbox_unread))
        if (canView || canRead) Row {
            if (canView) TextButton(onDetails) { Text(stringResource(R.string.inbox_details)) }
            if (canRead) TextButton(onRead, enabled = !busy) { Text(stringResource(R.string.inbox_read_one)) }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun InboxAlertSettings(alerts: InboxAlerts) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var enabled by remember { mutableStateOf(alerts.enabled()) }
    var requestedPermission by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        enabled = alerts.enabled()
    }
    LaunchedEffect(lifecycle, alerts) {
        alerts.prepareChannel()
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            enabled = alerts.enabled()
            awaitCancellation()
        }
    }
    TextButton(onClick = {
        if (!requestedPermission && Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestedPermission = true
            request.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else openAlertSettings(context)
    }) { Text(stringResource(if (enabled) R.string.inbox_manage_alerts else R.string.inbox_enable_alerts)) }
}

private fun openAlertSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= 26 && androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled())
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, InboxAlerts.CHANNEL)
    else if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
    context.startActivity(intent)
}
