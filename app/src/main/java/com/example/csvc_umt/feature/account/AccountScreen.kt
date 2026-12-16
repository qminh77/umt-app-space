package com.example.csvc_umt.feature.account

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
    var signOut by remember { mutableStateOf(false) }
    val profile =
        account.profile.takeIf {
            account.generation == state.generation && state.status == AccessStatus.READY
        }
    val back = { page = AccountPage.OVERVIEW }
    BackHandler(page != AccountPage.OVERVIEW, onBack = back)
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val title =
            when (page) {
                AccountPage.PASSWORD -> R.string.auth_change_password
                AccountPage.PREFERENCES -> R.string.ui_preferences
                AccountPage.OVERVIEW ->
                    if (state.status == AccessStatus.SIGNED_OUT) R.string.ui_account_sign_in_title
                    else R.string.nav_account
            }
        PageHeading(stringResource(title), if (page == AccountPage.OVERVIEW) null else back)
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
            PanelCard {
                for ((mode, label) in
                    listOf(
                        Appearance.SYSTEM to R.string.language_device,
                        Appearance.LIGHT to R.string.ui_light_mode,
                        Appearance.DARK to R.string.ui_dark_mode,
                    )) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(mode == appearance, { setAppearance(mode) })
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
                AccessStatus.SIGNED_OUT -> {
                    SignInForm(account.busy, model)
                    AccountLink(stringResource(R.string.ui_preferences)) {
                        page = AccountPage.PREFERENCES
                    }
                }
                AccessStatus.READY -> {
                    if (profile != null) {
                        PanelCard {
                            IconTile(R.drawable.ic_account)
                            Text(profile.name, style = MaterialTheme.typography.titleLarge)
                            Text(profile.username, style = MaterialTheme.typography.bodyMedium)
                            profile.email?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if ("auth.password.change" in profile.allowedActions)
                            AccountLink(stringResource(R.string.auth_change_password)) {
                                page = AccountPage.PASSWORD
                            }
                    } else if (account.error == null)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    AccountLink(stringResource(R.string.ui_preferences)) {
                        page = AccountPage.PREFERENCES
                    }
                }
                else -> {
                    StatePanel(state, onRetry)
                    AccountLink(stringResource(R.string.ui_preferences)) {
                        page = AccountPage.PREFERENCES
                    }
                }
            }
            if (state.status == AccessStatus.READY || state.status == AccessStatus.ERROR) {
                TextButton(
                    { signOut = true },
                    Modifier.fillMaxWidth(),
                    enabled = !account.busy,
                    colors =
                        ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                ) {
                    Text(stringResource(R.string.auth_sign_out))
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
                Button({
                    signOut = false
                    model.logout()
                }) {
                    Text(stringResource(R.string.auth_sign_out))
                }
            },
            dismissButton = {
                TextButton({ signOut = false }) { Text(stringResource(R.string.request_dismiss)) }
            },
        )
}

@Composable
private fun AccountLink(title: String, action: () -> Unit) {
    DestinationCard(action) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            UiIcon(R.drawable.ic_arrow)
        }
    }
}

@Composable
private fun LanguageOptions() {
    val current = AppCompatDelegate.getApplicationLocales().get(0)?.language.orEmpty()
    PanelCard {
        val languages =
            listOf(
                "" to stringResource(R.string.language_device),
                "vi" to "Tiếng Việt",
                "en" to "English",
            )
        for ((tag, label) in languages) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    tag == current,
                    {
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
    PanelCard {
        IconTile(R.drawable.ic_lock)
        SupportingText(stringResource(R.string.signed_out_description))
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
