package com.example.csvc_umt.feature.requests

import com.microsoft.fluentui.tokenized.controls.Button as FluentButton
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.semantics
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
    itemsIndexed(state.timeline, key = { _, event -> "history-" + event.id }) { index, entry ->
        val latest = index == state.timeline.lastIndex
        val colors = MaterialTheme.colorScheme
        val stamp = localTime(entry.createdAt)
        val accent = when (entry.action) {
            "booking.reject", "booking.rejected", "booking.cancel", "booking.cancelled" -> colors.error
            else -> if (latest) colors.primary else colors.onSurfaceVariant
        }
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                Modifier.weight(1f).drawBehind {
                    val x = 9.dp.toPx()
                    val y = 11.dp.toPx()
                    val gap = 12.dp.toPx() // LazyColumn spacing between events
                    if (index > 0) drawLine(colors.outlineVariant, Offset(x, -gap), Offset(x, y), 2.dp.toPx())
                    if (!latest) drawLine(colors.outlineVariant, Offset(x, y), Offset(x, size.height), 2.dp.toPx())
                    val center = Offset(x, y)
                    drawCircle(colors.surface, 8.dp.toPx(), center)
                    drawCircle(accent, (if (latest) 7.dp else 4.dp).toPx(), center)
                    if (latest) drawCircle(colors.surface, 3.dp.toPx(), center)
                }.padding(start = 30.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(timelineLabel(entry.action), style = MaterialTheme.typography.titleSmall,
                    color = if (latest) accent else colors.onSurface)
                entry.actorName?.takeIf(String::isNotBlank)?.let { SupportingText(it) }
                entry.reason?.takeIf(String::isNotBlank)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(stamp.substringAfterLast(' '), style = MaterialTheme.typography.labelLarge)
                Text(stamp.substringBeforeLast(' ', ""), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
        }
    }
}

internal val openingActions = setOf("booking.openRoom", "booking.open_room", "booking.room_opened", "OPEN_ROOM")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DecisionButtons(enabled: Boolean = true, onDecision: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        FluentButton(
            onClick = { onDecision("APPROVE") },
            text = stringResource(R.string.request_approve),
            enabled = enabled,
        )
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
            in openingActions -> R.string.ui_timeline_opened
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
