package com.example.csvc_umt.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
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
import com.example.csvc_umt.core.network.ApiError

@Composable
internal fun UiIcon(
    @DrawableRes icon: Int,
    description: String? = null,
    modifier: Modifier = Modifier,
) {
    Icon(painterResource(icon), description, modifier.size(22.dp))
}

@Composable
internal fun PageHeading(title: String, back: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (back != null)
            IconButton(back) { UiIcon(R.drawable.ic_back, stringResource(R.string.request_back)) }
        Text(
            title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
    }
}

@Composable
internal fun SectionHeading(title: String) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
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
internal fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
internal fun DestinationCard(
    onClick: () -> Unit,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (selected) colors.primaryContainer else colors.surface,
            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        ),
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
internal fun IconTile(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { UiIcon(icon) }
    }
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
            .padding(vertical = 10.dp),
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
    PanelCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(R.drawable.ic_search)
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
    OutlinedTextField(
        query,
        change,
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        leadingIcon = {
            IconButton(search) {
                UiIcon(R.drawable.ic_search, stringResource(R.string.request_search_button))
            }
        },
        trailingIcon = {
            if (query.isNotEmpty())
                TextButton({
                    change("")
                    focus.clearFocus()
                }) {
                    Text(stringResource(R.string.ui_clear))
                }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { search() }),
        shape = MaterialTheme.shapes.medium,
    )
}

@Composable
internal fun PrimaryAction(
    title: String,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    action: () -> Unit,
) {
    Button(
        action,
        Modifier.fillMaxWidth().heightIn(min = 50.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
    ) {
        if (icon != null) {
            UiIcon(icon)
            Spacer(Modifier.width(8.dp))
        }
        Text(title)
    }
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
