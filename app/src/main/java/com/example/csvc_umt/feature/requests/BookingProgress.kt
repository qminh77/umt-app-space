package com.example.csvc_umt.feature.requests

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.*

internal fun LazyListScope.bookingProgress(state: RequestsState, onDecision: (String) -> Unit) {
    item {
        HorizontalDivider()
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeading(stringResource(R.string.request_timeline))
            for (task in state.tasks) {
                Text(
                    stringResource(R.string.ui_active_approval_step, task.stepName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (state.tasks.isNotEmpty() && !state.writing && !state.loading) {
                DecisionButtons(onDecision = onDecision)
            }
            if (
                state.timeline.isEmpty() &&
                    state.tasks.isEmpty() &&
                    !state.loading &&
                    state.error == null
            ) {
                SupportingText(stringResource(R.string.ui_timeline_empty))
            }
        }
    }
    items(state.timeline, key = { it.id }) { entry ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(timelineLabel(entry.action), style = MaterialTheme.typography.titleSmall)
            SupportingText(
                listOfNotNull(
                        entry.actorName?.takeIf(String::isNotBlank),
                        localTime(entry.createdAt),
                    )
                    .joinToString(" · ")
            )
            entry.reason?.takeIf(String::isNotBlank)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider(Modifier.padding(top = 5.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DecisionButtons(enabled: Boolean = true, onDecision: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Button({ onDecision("APPROVE") }, enabled = enabled, shape = MaterialTheme.shapes.medium) {
            Text(stringResource(R.string.request_approve))
        }
        for (action in listOf("REQUEST_CHANGES", "REJECT")) {
            TextButton({ onDecision(action) }, enabled = enabled) {
                Text(stringResource(decisionLabel(action)))
            }
        }
    }
}

@Composable
private fun timelineLabel(action: String): String {
    val label =
        when (action) {
            "booking.create",
            "booking.created",
            "booking.submit" -> R.string.ui_timeline_created
            "booking.resubmit",
            "booking.resubmitted" -> R.string.ui_timeline_resubmitted
            "booking.openRoom", "booking.open_room", "booking.room_opened", "OPEN_ROOM" -> R.string.open_success
            "booking.approved" -> R.string.status_approved
            "booking.approve" -> R.string.ui_timeline_approved_step
            "booking.rejected",
            "booking.reject" -> R.string.status_rejected
            "booking.cancel",
            "booking.cancelled" -> R.string.status_cancelled
            "booking.changes_requested",
            "booking.request_changes" -> R.string.ui_timeline_changes_requested
            else -> R.string.ui_booking_updated
        }
    return stringResource(label)
}
