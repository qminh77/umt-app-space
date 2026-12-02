package com.example.csvc_umt.feature.requests

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.csvc_umt.R
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.ui.*
import com.example.csvc_umt.feature.requests.data.Booking
import com.example.csvc_umt.feature.requests.data.BookingMinutes
import com.example.csvc_umt.feature.requests.data.PublicationStatus
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun MinutesSection(
    booking: Booking,
    result: ApiResult<BookingMinutes>,
    model: RequestsViewModel,
    refreshing: Boolean,
) {
    val retry = { model.refreshMinutes(booking) }
    if (result is ApiResult.Failure) {
        when (result.error) {
            ApiError.FORBIDDEN -> return
            ApiError.NOT_FOUND -> ContentSection {
                SectionHeading(stringResource(R.string.minutes_title))
                SupportingText(stringResource(R.string.minutes_unavailable))
                if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                else TextButton(retry) { Text(stringResource(R.string.retry)) }
            }
            else -> FailurePanel(result.error, retry)
        }
        return
    }
    val record = (result as ApiResult.Success).value
    var viewing by remember(booking.id, record) { mutableStateOf(false) }
    ContentSection {
        if (record.readable) {
            TextButton(onClick = { viewing = true }, modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp)) {
                UiIcon(R.drawable.ic_requests)
                Text(stringResource(R.string.minutes_view), Modifier.weight(1f).padding(start = 10.dp),
                    style = MaterialTheme.typography.titleMedium)
                UiIcon(R.drawable.ic_arrow)
            }
            if (viewing) {
                LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewing = false }
                Dialog(
                    onDismissRequest = { viewing = false },
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        securePolicy = SecureFlagPolicy.SecureOn,
                    ),
                ) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.safeDrawingPadding().padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.minutes_title), Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleMedium)
                                TextButton({ viewing = false }) { Text(stringResource(R.string.minutes_close)) }
                            }
                            val pdf by produceState<ApiResult<ByteArray>?>(null, record) {
                                value = model.readMinutes(booking, record)
                            }
                            when (val loaded = pdf) {
                                null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                                is ApiResult.Failure -> FailurePanel(loaded.error) {
                                    viewing = false
                                    retry()
                                }
                                is ApiResult.Success -> PdfPages(loaded.value)
                            }
                        }
                    }
                }
            }
        } else {
            SectionHeading(stringResource(R.string.minutes_title))
            val label = when (record.status) {
                PublicationStatus.QUEUED -> R.string.minutes_queued
                PublicationStatus.PROCESSING -> R.string.minutes_processing
                PublicationStatus.REVOKED -> R.string.minutes_revoked
                PublicationStatus.FAILED -> R.string.minutes_failed
                PublicationStatus.SOURCE_NOT_READY -> R.string.minutes_source_not_ready
                PublicationStatus.NOT_ISSUED -> R.string.minutes_empty
                PublicationStatus.READY -> R.string.minutes_unavailable
            }
            SupportingText(stringResource(label))
            if (refreshing) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else if (record.status != PublicationStatus.REVOKED) {
                TextButton(retry) { Text(stringResource(R.string.retry)) }
            }
        }
    }
}

private data class RenderedPage(val bitmap: Bitmap, val count: Int)

private fun renderPage(cache: File, bytes: ByteArray, index: Int): RenderedPage {
    // PdfRenderer needs a seekable descriptor. Unlink the file before writing any data.
    val tmp = File.createTempFile("minutes", ".pdf", cache)
    try {
        return tmp.outputStream().use { output ->
            ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                if (!tmp.delete()) throw IOException()
                output.write(bytes)
                output.flush()
                PdfRenderer(fd).use { renderer ->
                    renderer.openPage(index).use { page ->
                        val scale = 2048f / maxOf(page.width, page.height)
                        val bitmap = Bitmap.createBitmap(
                            (page.width * scale).toInt().coerceAtLeast(1),
                            (page.height * scale).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888,
                        )
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        RenderedPage(bitmap, renderer.pageCount)
                    }
                }
            }
        }
    } finally {
        tmp.delete()
    }
}

@Composable
private fun PdfPages(bytes: ByteArray) {
    val cache = LocalContext.current.cacheDir
    var page by remember(bytes) { mutableIntStateOf(0) }
    var zoom by remember { mutableStateOf(false) }
    key(bytes, page) {
        var failed by remember { mutableStateOf(false) }
        val rendered by produceState<RenderedPage?>(null) {
            value = withContext(Dispatchers.IO) {
                try {
                    renderPage(cache, bytes, page)
                } catch (_: IOException) {
                    null
                } catch (_: RuntimeException) {
                    null
                }
            }
            if (value == null) failed = true
        }
        val current = rendered
        if (current == null) {
            if (failed) Text(stringResource(R.string.error_invalid_response))
            else LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            val number = stringResource(R.string.minutes_page, page + 1, current.count)
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(number)
                    TextButton({ zoom = !zoom }) {
                        Text(stringResource(if (zoom) R.string.minutes_reset else R.string.minutes_zoom))
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    val width = if (zoom) maxWidth * 2 else maxWidth
                    Box(Modifier.horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState())) {
                        Image(current.bitmap.asImageBitmap(), number,
                            Modifier.width(width).aspectRatio(current.bitmap.width.toFloat() / current.bitmap.height))
                    }
                }
                if (current.count > 1) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton({ page-- }, enabled = page > 0) { Text(stringResource(R.string.request_previous)) }
                        TextButton({ page++ }, enabled = page + 1 < current.count) { Text(stringResource(R.string.request_next)) }
                    }
                }
            }
        }
    }
}
