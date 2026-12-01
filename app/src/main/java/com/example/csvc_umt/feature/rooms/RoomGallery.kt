package com.example.csvc_umt.feature.rooms

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.csvc_umt.R
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.rooms.data.*
import java.time.*

@Composable
internal fun RoomGallery(state: RoomsState, model: RoomsViewModel) {
    val photos = state.photos
    var expanded by remember(state.room?.id) { mutableStateOf(false) }
    var index by remember(state.room?.id) { mutableIntStateOf(0) }
    val selected = photos.getOrNull(index)
    LaunchedEffect(selected?.id) { selected?.let(model::showPhoto) }
    @Composable
