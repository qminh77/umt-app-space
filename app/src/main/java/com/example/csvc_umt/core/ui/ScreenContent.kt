package com.example.csvc_umt.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.example.csvc_umt.R
import com.example.csvc_umt.app.AccessStatus
import com.example.csvc_umt.app.AppState
import com.example.csvc_umt.core.network.ApiError

@Composable
fun ScreenContent(title: String? = null, description: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(dimensionResource(R.dimen.screen_padding)),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.content_spacing)),
    ) {
        if (title != null) Text(title, style = MaterialTheme.typography.headlineMedium)
        if (description != null) Text(
            description,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
        content()
    }
}

@Composable
fun StatePanel(state: AppState, onRetry: () -> Unit) {
    val title =
        when (state.status) {
            AccessStatus.CONFIGURATION_REQUIRED -> R.string.config_title
            AccessStatus.SIGNED_OUT -> R.string.signed_out_title
            AccessStatus.LOADING -> R.string.loading_title
            AccessStatus.READY -> R.string.ready_title
            AccessStatus.ERROR -> R.string.error_title
        }
    val message =
        when (state.status) {
            AccessStatus.CONFIGURATION_REQUIRED -> R.string.config_description
            AccessStatus.SIGNED_OUT -> R.string.signed_out_description
            AccessStatus.LOADING -> R.string.loading_description
            AccessStatus.READY -> R.string.ready_description
            AccessStatus.ERROR -> errorMessage(state.error)
        }
    ContentSection {
        SectionHeading(stringResource(title))
        SupportingText(stringResource(message))
        if (state.status == AccessStatus.LOADING) CircularProgressIndicator()
        if (state.status == AccessStatus.ERROR) {
            PrimaryAction(stringResource(R.string.retry), action = onRetry)
        }
    }
}

internal fun errorMessage(error: ApiError?): Int =
    when (error) {
        ApiError.RETRY_ACTION -> R.string.session_retry_action
        ApiError.UNAUTHORIZED -> R.string.error_unauthorized
        ApiError.FORBIDDEN -> R.string.error_forbidden
        ApiError.NOT_FOUND -> R.string.error_not_found
        ApiError.CONFLICT -> R.string.error_conflict
        ApiError.RATE_LIMITED -> R.string.error_rate_limited
        ApiError.INVALID_REQUEST -> R.string.error_invalid_request
        ApiError.INVALID_RESPONSE -> R.string.error_invalid_response
        ApiError.SERVER -> R.string.error_server
        ApiError.NETWORK,
        null -> R.string.error_network
    }
