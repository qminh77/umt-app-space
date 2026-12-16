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
    fun Preview(modifier: Modifier) {
        val bitmap = state.photo
        if (bitmap != null) {
            Image(
                bitmap.asImageBitmap(),
                selected?.originalName,
                modifier,
                contentScale = ContentScale.Fit,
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
    ContentSection {
        Preview(Modifier.fillMaxWidth().height(180.dp).clip(MaterialTheme.shapes.medium))
        if (selected == null && !state.loading)
            Text(
                stringResource(R.string.ui_room_empty_photos),
                style = MaterialTheme.typography.labelMedium,
            )
        if (selected != null) {
            state.photoError?.let { FailurePanel(it) { model.showPhoto(selected) } }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton({ expanded = true }) { Text(stringResource(R.string.rooms_images)) }
                Text(
                    stringResource(R.string.ui_photo_index, index + 1, photos.size),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
    if (expanded && selected != null)
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text(stringResource(R.string.rooms_images)) },
            text = {
                Column {
                    if (state.photo != null) {
                        var scale by remember(selected.id) { mutableFloatStateOf(1f) }
                        var offset by
                            remember(selected.id) {
                                mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
                            }
                        BoxWithConstraints(Modifier.fillMaxWidth().height(260.dp).clipToBounds()) {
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
                    } else Preview(Modifier.fillMaxWidth().height(220.dp))
                    PageControls(index + 1, photos.size, true) { index = it - 1 }
                    state.photoError?.let { FailurePanel(it) { model.showPhoto(selected) } }
                }
            },
            confirmButton = {
                TextButton({ expanded = false }) { Text(stringResource(R.string.request_dismiss)) }
            },
        )
}
