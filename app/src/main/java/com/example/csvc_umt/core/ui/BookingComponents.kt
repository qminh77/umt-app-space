package com.example.csvc_umt.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.csvc_umt.R
import com.microsoft.fluentui.theme.token.controlTokens.ButtonSize
import com.microsoft.fluentui.tokenized.controls.Button as FluentButton
import com.microsoft.fluentui.tokenized.controls.Label
import com.microsoft.fluentui.tokenized.controls.TextField as FluentTextField
import com.example.csvc_umt.core.network.ApiError

@Composable
internal fun UiIcon(
    @DrawableRes icon: Int,
    description: String? = null,
    modifier: Modifier = Modifier,
) {
    val chevron = icon == R.drawable.ic_arrow || icon == R.drawable.ic_dropdown
    Icon(
        painterResource(icon),
        description,
        modifier.size(if (chevron) 18.dp else 22.dp),
        tint = if (chevron) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current,
    )
}

@Composable
internal fun BackAction(onBack: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onBack, enabled = enabled) {
        UiIcon(R.drawable.ic_back, stringResource(R.string.request_back))
    }
}

@Composable
internal fun SectionHeading(title: String) {
    Label(
        text = title,
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        textColorOverride = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
internal fun ContentSection(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
internal fun ContentGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
internal fun LeadingIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    Icon(painterResource(icon), null, modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun ListRow(
    onClick: () -> Unit,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (selected) 8.dp else 0.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
    HorizontalDivider()
}

@Composable
internal fun SupportingText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            label,
            Modifier.weight(0.42f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, Modifier.weight(0.58f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun StatusLabel(label: String, background: Color, foreground: Color) {
    Surface(shape = MaterialTheme.shapes.small, color = background, contentColor = foreground) {
        Text(
            label,
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
internal fun EmptyPanel(title: String, action: (@Composable () -> Unit)? = null) {
    ContentGroup {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
        action?.invoke()
    }
}

@Composable
internal fun FailurePanel(error: ApiError, retry: (() -> Unit)? = null) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(stringResource(errorMessage(error)), style = MaterialTheme.typography.bodyMedium)
            if (retry != null) TextButton(retry) { Text(stringResource(R.string.retry)) }
        }
    }
}

@Composable
internal fun SearchControl(
    query: String,
    change: (String) -> Unit,
    label: String,
    submit: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val search = {
        focus.clearFocus()
        submit()
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FluentTextField(
            value = query,
            onValueChange = change,
            modifier = Modifier.weight(1f),
            hintText = label,
            textFieldContentDescription = label,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
        )
        IconButton(search) {
            UiIcon(R.drawable.ic_search, stringResource(R.string.request_search_button))
        }
    }
}

@Composable
internal fun SectionTabs(
    labels: List<Int>,
    selected: Int,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit,
) {
    PrimaryTabRow(selectedTabIndex = selected, containerColor = Color.Transparent) {
        labels.forEachIndexed { index, label ->
            Tab(
                selected = selected == index,
                enabled = enabled,
                onClick = { onSelect(index) },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Box(
                    Modifier.heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelLarge,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun PrimaryAction(
    title: String,
    enabled: Boolean = true,
    action: () -> Unit,
) {
    FluentButton(
        onClick = action,
        text = title,
        contentDescription = title,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        size = ButtonSize.Large,
        enabled = enabled,
    )
}

@Composable
internal fun ActionBar(content: @Composable ColumnScope.() -> Unit) {
    Column {
        HorizontalDivider()
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

@Composable
internal fun PageControls(page: Int, pages: Int, enabled: Boolean, change: (Int) -> Unit) {
    if (pages <= 1) return
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton({ change(page - 1) }, enabled = enabled && page > 1) {
            Text(stringResource(R.string.request_previous))
        }
        Text(
            stringResource(R.string.request_page, page, pages),
            style = MaterialTheme.typography.labelMedium,
        )
        TextButton({ change(page + 1) }, enabled = enabled && page < pages) {
            Text(stringResource(R.string.request_next))
        }
    }
}
