package com.example.csvc_umt.feature.account

import android.view.LayoutInflater
import android.widget.TextView
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.viewinterop.AndroidView
import com.example.csvc_umt.feature.account.data.AccountProfile
import com.microsoft.fluentui.tokenized.controls.Button as FluentButton
import com.microsoft.fluentui.tokenized.controls.RadioButton
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.csvc_umt.R
import com.example.csvc_umt.app.*
import com.example.csvc_umt.core.ui.*

private enum class AccountPage {
    OVERVIEW,
    PASSWORD,
    PREFERENCES,
}

@Composable
internal fun AccountScreen(
    state: AppState,
    model: AccountViewModel,
    onRetry: () -> Unit,
    appearance: Appearance,
    setAppearance: (Appearance) -> Unit,
) {
    val account by model.state.collectAsStateWithLifecycle()
    var page by rememberSaveable(state.generation) { mutableStateOf(AccountPage.OVERVIEW) }
    var signOut by remember(state.generation) { mutableStateOf(false) }
    val profile =
        account.profile.takeIf {
            account.generation == state.generation && state.status == AccessStatus.READY
        }
    val back = { page = AccountPage.OVERVIEW }
    BackHandler(page != AccountPage.OVERVIEW, onBack = back)
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (page != AccountPage.OVERVIEW) BackAction(back)
        if (account.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        account.error?.let {
            if (
                state.status == AccessStatus.SIGNED_OUT &&
                    it == com.example.csvc_umt.core.network.ApiError.UNAUTHORIZED
            ) {
                Text(
                    stringResource(R.string.ui_sign_in_failure),
                    color = MaterialTheme.colorScheme.error,
                )
            } else
                FailurePanel(
                    it,
                    if (state.status == AccessStatus.READY && profile == null) model::retryProfile
                    else null,
                )
        }
        if (page == AccountPage.PREFERENCES) {
            SectionHeading(stringResource(R.string.language))
            LanguageOptions()
            SectionHeading(stringResource(R.string.ui_appearance))
            ContentGroup {
                for ((mode, label) in
                    listOf(
                        Appearance.SYSTEM to R.string.language_device,
                        Appearance.LIGHT to R.string.ui_light_mode,
                        Appearance.DARK to R.string.ui_dark_mode,
                    )) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = mode == appearance, onClick = { setAppearance(mode) })
                        TextButton({ setAppearance(mode) }) { Text(stringResource(label)) }
                    }
                }
            }
        } else if (
            page == AccountPage.PASSWORD &&
                profile?.allowedActions?.contains("auth.password.change") == true
        ) {
            PasswordForm(account.busy, model)
        } else {
            when (state.status) {
                AccessStatus.SIGNED_OUT -> SignInForm(account.busy, model)
                AccessStatus.READY -> {
                    if (profile != null) AccountIdentity(profile)
                    else if (account.error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                else -> StatePanel(state, onRetry)
            }
            Column(Modifier.fillMaxWidth()) {
                if (profile != null) {
                    SectionHeading(stringResource(R.string.account_settings))
                    Spacer(Modifier.height(4.dp))
                }
                if (profile?.allowedActions?.contains("auth.password.change") == true) {
                    AccountLink(R.drawable.ic_lock, stringResource(R.string.auth_change_password)) {
                        page = AccountPage.PASSWORD
                    }
                }
                val locale = LocalConfiguration.current.locales[0]
                val mode = when (appearance) {
                    Appearance.SYSTEM -> R.string.account_system_theme
                    Appearance.LIGHT -> R.string.ui_light_mode
                    Appearance.DARK -> R.string.ui_dark_mode
                }
                AccountLink(
                    R.drawable.ic_settings,
                    stringResource(R.string.ui_preferences),
                    locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) } +
                        " · " + stringResource(mode),
                ) { page = AccountPage.PREFERENCES }
                if (state.status == AccessStatus.READY || state.status == AccessStatus.ERROR) {
                    Spacer(Modifier.height(12.dp))
                    AccountLink(
                        R.drawable.ic_sign_out,
                        stringResource(R.string.auth_sign_out),
                        enabled = !account.busy,
                        destructive = true,
                    ) { signOut = true }
                }
            }
        }
    }
    if (signOut)
        AlertDialog(
            { signOut = false },
            title = { Text(stringResource(R.string.auth_sign_out)) },
            text = { Text(stringResource(R.string.ui_sign_out_confirm)) },
            confirmButton = {
                FluentButton(
                    text = stringResource(R.string.auth_sign_out),
                    onClick = {
                        signOut = false
                        model.logout()
                    },
                )
            },
            dismissButton = {
                TextButton({ signOut = false }) { Text(stringResource(R.string.request_dismiss)) }
            },
        )
}

@Composable
private fun AccountIdentity(profile: AccountProfile) {
    val name = profile.name.trim().ifBlank { profile.username }
    val initials = remember(name) {
        val words = name.substringBefore(" (").split(Regex("""\s+""")).filter(String::isNotEmpty)
        listOfNotNull(words.firstOrNull(), words.lastOrNull()?.takeIf { words.size > 1 })
            .joinToString("") { it.take(it.offsetByCodePoints(0, 1)) }.uppercase()
    }
    val colors = MaterialTheme.colorScheme
    AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { LayoutInflater.from(it).inflate(R.layout.account_identity, null, false) },
        update = { view ->
            view.findViewById<TextView>(R.id.profileInitials).apply {
                text = initials
                setTextColor(colors.onPrimaryContainer.toArgb())
                backgroundTintList = android.content.res.ColorStateList.valueOf(colors.primaryContainer.toArgb())
            }
            view.findViewById<TextView>(R.id.profileName).apply {
                text = name
                setTextColor(colors.onBackground.toArgb())
            }
        },
    )
    ContentGroup {
        if (profile.username.isNotBlank() && profile.username != name)
            InfoLine(stringResource(R.string.account_username), profile.username)
        profile.email?.takeIf { it.isNotBlank() && it != profile.username }?.let {
            InfoLine(stringResource(R.string.account_email), it)
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

@Composable
private fun AccountLink(
    icon: Int,
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    action: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = when {
        !enabled -> colors.onSurfaceVariant
        destructive -> colors.error
        else -> colors.onSurface
    }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = action)
            .heightIn(min = 56.dp).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides tint) { UiIcon(icon) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = tint)
            summary?.let { SupportingText(it) }
        }
        if (!destructive) UiIcon(R.drawable.ic_arrow)
    }
}

@Composable
private fun LanguageOptions() {
    val current = AppCompatDelegate.getApplicationLocales().get(0)?.language.orEmpty()
    ContentGroup {
        val languages =
            listOf(
                "" to stringResource(R.string.language_device),
                "vi" to "Tiếng Việt",
                "en" to "English",
            )
        for ((tag, label) in languages) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = tag == current,
                    onClick = {
                        AppCompatDelegate.setApplicationLocales(
                            LocaleListCompat.forLanguageTags(tag)
                        )
                    },
                )
                TextButton({
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                }) {
                    Text(label)
                }
            }
        }
    }
}

@Composable
private fun SignInForm(busy: Boolean, model: AccountViewModel) {
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val enabled = !busy && login.isNotBlank() && password.isNotEmpty()
    val submit = {
        if (enabled) {
            focus.clearFocus()
            model.login(login, password)
            password = ""
        }
    }
    ContentGroup {
        OutlinedTextField(
            login,
            { login = it },
            Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !busy,
            label = { Text(stringResource(R.string.auth_login_id)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
        )
        PasswordField(R.string.auth_password, password, !busy, submit) { password = it }
        PrimaryAction(stringResource(R.string.auth_sign_in), enabled, action = submit)
    }
}

@Composable
private fun PasswordForm(busy: Boolean, model: AccountViewModel) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val enabled = !busy && current.length in 8..200 && new.length in 12..128 && new == confirmation
    val submit = {
        if (enabled) {
            focus.clearFocus()
            model.password(current, new)
            current = ""
            new = ""
            confirmation = ""
        }
    }
    ContentSection {
        PasswordField(R.string.auth_old_password, current, !busy) { current = it }
        PasswordField(R.string.auth_new_password, new, !busy) { new = it }
        Text(stringResource(R.string.ui_password_rules), style = MaterialTheme.typography.bodySmall)
        PasswordField(R.string.auth_confirm_password, confirmation, !busy, submit) {
            confirmation = it
        }
        if (confirmation.isNotEmpty() && new != confirmation)
            Text(
                stringResource(R.string.ui_password_mismatch),
                color = MaterialTheme.colorScheme.error,
            )
        PrimaryAction(stringResource(R.string.auth_change_password), enabled, action = submit)
    }
}

@Composable
private fun PasswordField(
    label: Int,
    value: String,
    enabled: Boolean,
    submit: (() -> Unit)? = null,
    change: (String) -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value,
        change,
        Modifier.fillMaxWidth(),
        singleLine = true,
        enabled = enabled,
        label = { Text(stringResource(label)) },
        visualTransformation =
            if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton({ visible = !visible }) {
                Text(
                    stringResource(
                        if (visible) R.string.ui_hide_password else R.string.ui_show_password
                    )
                )
            }
        },
        keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = if (submit != null) ImeAction.Done else ImeAction.Next,
            ),
        keyboardActions =
            KeyboardActions(
                onDone = { submit?.invoke() },
                onNext = { focus.moveFocus(FocusDirection.Down) },
            ),
    )
}
