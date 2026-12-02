package com.example.csvc_umt.core.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import com.example.csvc_umt.R
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
internal fun DateControl(
    label: Int,
    date: LocalDate,
    modifier: Modifier = Modifier,
    change: (LocalDate) -> Unit,
) {
    val context = LocalContext.current
    val dateDescription =
        stringResource(label) + " " + date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
    OutlinedButton(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        onClick = {
            DatePickerDialog(
                    context,
                    { _, y, m, d -> change(LocalDate.of(y, m + 1, d)) },
                    date.year,
                    date.monthValue - 1,
                    date.dayOfMonth,
                )
                .show()
        },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                Modifier.semantics { contentDescription = dateDescription },
            )
        }
    }
}

@Composable
internal fun TimeControl(
    label: Int,
    time: LocalTime,
    modifier: Modifier = Modifier,
    change: (LocalTime) -> Unit,
) {
    val context = LocalContext.current
    OutlinedButton(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        onClick = {
            TimePickerDialog(
                    context,
                    { _, h, m -> change(LocalTime.of(h, m)) },
                    time.hour,
                    time.minute,
                    true,
                )
                .show()
        },
    ) {
        Text(stringResource(label) + " · " + time.format(DateTimeFormatter.ofPattern("HH:mm")))
    }
}

@Composable
internal fun <T> ChoiceMenu(
    label: String,
    options: List<T>,
    title: (T) -> String,
    select: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        OutlinedButton(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            onClick = { expanded = true },
            enabled = options.isNotEmpty(),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(label, Modifier.weight(1f))
            UiIcon(R.drawable.ic_dropdown)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            for (option in options) DropdownMenuItem(
                text = { Text(title(option)) },
                onClick = {
                    expanded = false
                    select(option)
                },
            )
        }
    }
}
