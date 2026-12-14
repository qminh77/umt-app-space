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

