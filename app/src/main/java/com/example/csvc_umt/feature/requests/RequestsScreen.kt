package com.example.csvc_umt.feature.requests

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.csvc_umt.R
import com.example.csvc_umt.core.network.ApiResult
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.requests.data.Booking
import com.example.csvc_umt.feature.requests.data.BookingPeriod
import com.example.csvc_umt.feature.rooms.rangeLabel

