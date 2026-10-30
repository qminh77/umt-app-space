package com.example.csvc_umt.feature.rooms

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.rooms.data.*
import java.time.*
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal enum class RoomStage {
    CATALOG,
    DETAIL,
    CALENDAR,
}

internal enum class CalendarMode {
    DAY,
    WEEK,
    MONTH,
    AGENDA,
}

