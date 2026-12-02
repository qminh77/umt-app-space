package com.example.csvc_umt.feature.reservation

import com.microsoft.fluentui.tokenized.controls.BasicChip
import com.microsoft.fluentui.tokenized.controls.ToggleSwitch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.*
import java.time.DayOfWeek

@Composable
internal fun RecurrenceControls(d: ReservationDraft) {
    ContentSection {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionHeading(stringResource(R.string.reserve_repeat))
            ToggleSwitch(checkedState = d.frequency != null, onValueChange = { d.frequency = if (it) "WEEKLY" else null })
        }
        if (d.frequency != null) {
            val choices =
                mapOf(
                    "DAILY" to stringResource(R.string.reserve_daily),
                    "WEEKLY" to stringResource(R.string.reserve_weekly),
                    "MONTHLY" to stringResource(R.string.reserve_monthly),
                )
            ChoiceMenu(
                choices.getValue(requireNotNull(d.frequency)),
                choices.keys.toList(),
                choices::getValue,
            ) {
                d.frequency = it
            }
            if (d.frequency == "WEEKLY") {
                val dayNames =
                    DayOfWeek.values().associate { day ->
                        day.value % 7 to
                            day.getDisplayName(
                                java.time.format.TextStyle.FULL,
                                LocalConfiguration.current.locales[0],
                            )
                    }
                ChoiceMenu(
                    stringResource(R.string.reserve_weekdays) +
                        " · " +
                        d.days.joinToString { dayNames.getValue(it) },
                    dayNames.keys.toList(),
                    { (if (it in d.days) "✓ " else "") + dayNames.getValue(it) },
                ) {
                    d.days = if (it in d.days) d.days - it else d.days + it
                }
            }
            BasicChip(
                label = stringResource(R.string.reserve_until),
                selected = d.until != null,
                onClick = { d.until = if (d.until == null) d.endDate else null },
            )
            d.until?.let { DateControl(R.string.reserve_until, it) { value -> d.until = value } }
            OutlinedTextField(
                d.interval,
                { if (it.length <= 3 && it.all(Char::isDigit)) d.interval = it },
                label = { Text(stringResource(R.string.reserve_interval)) },
            )
            OutlinedTextField(
                d.count,
                { if (it.length <= 3 && it.all(Char::isDigit)) d.count = it },
                label = { Text(stringResource(R.string.reserve_occurrences)) },
            )
        }
    }
}
