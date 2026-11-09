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
            ContentSection {
