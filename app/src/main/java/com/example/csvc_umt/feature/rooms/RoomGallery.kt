package com.example.csvc_umt.feature.rooms

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun RoomThumbnail(roomId: String, forBooking: Boolean, model: RoomsViewModel) {
    key(model, roomId, forBooking) {
        val bitmap by produceState<android.graphics.Bitmap?>(null) {
            value = model.thumbnail(roomId, forBooking)
        }
        val frame = Modifier.size(width = 100.dp, height = 76.dp).clip(MaterialTheme.shapes.medium)
        val cover = bitmap
        if (cover != null) {
            Image(cover.asImageBitmap(), null, frame, contentScale = ContentScale.Crop)
        } else {
            Image(painterResource(R.drawable.illustration_room), null, frame, contentScale = ContentScale.Crop)
        }
    }
}

@Composable
internal fun RoomGallery(state: RoomsState, model: RoomsViewModel) {
    val photos = state.photos
    var expanded by remember(state.room?.id) { mutableStateOf(false) }
    var index by remember(state.room?.id) { mutableIntStateOf(0) }
    val selected = photos.getOrNull(index)
    LaunchedEffect(selected?.id) { selected?.let(model::showPhoto) }
    @Composable
    fun Preview(modifier: Modifier, scale: ContentScale = ContentScale.Fit) {
        val bitmap = state.photo
        if (bitmap != null) {
            Image(
                bitmap.asImageBitmap(),
                state.room?.displayName,
                modifier,
                contentScale = scale,
            )
        } else {
            Box(modifier, contentAlignment = Alignment.Center) {
                if (state.imageLoading) CircularProgressIndicator()
                else if (state.photoError == null)
                    Image(
                        painterResource(R.drawable.illustration_room),
                        null,
                        Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
            }
        }
    }
    val canExpand = selected != null && state.photo != null
    val galleryLabel = stringResource(R.string.rooms_images)
    Box(Modifier.fillMaxWidth().heightIn(max = 300.dp).aspectRatio(1.9f)) {
        val openPhoto = if (canExpand) {
            Modifier.clickable(role = Role.Button, onClickLabel = galleryLabel) { expanded = true }
        } else Modifier
        Preview(Modifier.fillMaxSize().then(openPhoto), ContentScale.Crop)
        Surface(
            modifier = Modifier.padding(12.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        ) { BackAction(model::back) }
        if (canExpand) {
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                color = Color.Black.copy(alpha = 0.68f),
                contentColor = Color.White,
                shape = MaterialTheme.shapes.small,
            ) {
                Text(
                    if (photos.size > 1) stringResource(R.string.ui_photo_index, index + 1, photos.size)
                    else galleryLabel,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
    if (selected != null) state.photoError?.let { error ->
        Box(Modifier.padding(20.dp)) { FailurePanel(error) { model.showPhoto(selected) } }
    }
    if (expanded && selected != null)
        Dialog(
            onDismissRequest = { expanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(state.room?.displayName ?: galleryLabel, Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium)
                        TextButton({ expanded = false }) {
                            Text(stringResource(R.string.request_dismiss))
                        }
                    }
                    if (state.photo != null) {
                        var scale by remember(selected.id) { mutableFloatStateOf(1f) }
                        var offset by
                            remember(selected.id) {
                                mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
                            }
                        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                            val zoom = rememberTransformableState { change, pan, _ ->
                                scale = (scale * change).coerceIn(1f, 4f)
                                val limitX = constraints.maxWidth * (scale - 1f) / 2f
                                val limitY = constraints.maxHeight * (scale - 1f) / 2f
                                offset =
                                    androidx.compose.ui.geometry.Offset(
                                        (offset.x + pan.x).coerceIn(-limitX, limitX),
                                        (offset.y + pan.y).coerceIn(-limitY, limitY),
                                    )
                            }
                            Preview(
                                Modifier.fillMaxSize().transformable(zoom).graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                }
                            )
                        }
                    } else Preview(Modifier.fillMaxWidth().weight(1f))
                    PageControls(index + 1, photos.size, true) { index = it - 1 }
                    state.photoError?.let { FailurePanel(it) { model.showPhoto(selected) } }
                }
            }
        }
}
