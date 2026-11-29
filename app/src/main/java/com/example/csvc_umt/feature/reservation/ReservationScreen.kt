package com.example.csvc_umt.feature.reservation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.account.data.AccountProfile
import com.example.csvc_umt.feature.reservation.data.*
import com.example.csvc_umt.feature.rooms.campusZone
import com.example.csvc_umt.feature.rooms.data.*
import com.example.csvc_umt.feature.rooms.displayName
import com.example.csvc_umt.feature.rooms.rangeLabel
import java.time.*
import kotlinx.serialization.json.*

@Composable
internal fun ReservationScreen(
    model: ReservationViewModel,
    user: AccountProfile,
    openReceipt: ((String) -> Unit)? = null,
    close: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val d = model.draft
    val locale = if (LocalConfiguration.current.locales[0].language == "en") "en-US" else "vi-VN"
    val start = d.date.atTime(d.start).atZone(campusZone).toInstant()
    val end = d.endDate.atTime(d.end).atZone(campusZone).toInstant()
    val range = TimeRange(start.toString(), end.toString())
    val purpose = state.purposes.find { it.key == d.purposeKey } ?: state.purposes.firstOrNull()
    LaunchedEffect(purpose?.key) {
        if (model.editing == null && purpose?.settings?.requireOrg == true) model.organizations()
    }
    val back = {
        if (!state.busy) {
            if (d.review && state.receipt == null) d.review = false else close()
        }
    }
    BackHandler(onBack = back)
