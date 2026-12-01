package com.example.csvc_umt.app

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.example.csvc_umt.R
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.account.AccountViewModel
import com.example.csvc_umt.feature.changes.*
import com.example.csvc_umt.feature.requests.*
import com.example.csvc_umt.feature.requests.data.Booking
import com.example.csvc_umt.feature.reservation.*
import com.example.csvc_umt.feature.rooms.*
import com.example.csvc_umt.feature.rooms.data.*

internal class EditorNavigation : ViewModel() {
    var changeBooking: Booking? = null
    var target: EditorTarget? = null
    var refreshBookings by mutableIntStateOf(0)
}

