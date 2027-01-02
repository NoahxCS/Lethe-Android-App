package com.projectlethe.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.projectlethe.app.data.ViewOutcomeV2
import com.projectlethe.app.ui.theme.LetheAmber
import com.projectlethe.app.ui.theme.LetheBlue
import com.projectlethe.app.ui.theme.LetheGlassBorderSoft
import com.projectlethe.app.ui.theme.LetheMuted
import com.projectlethe.app.ui.theme.LetheRose
import com.projectlethe.app.ui.theme.LetheSurface
import com.projectlethe.app.ui.theme.LetheTeal
import com.projectlethe.app.ui.theme.LetheText
import com.projectlethe.app.ui.theme.LetheWell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Everything the in-app viewer needs to display one decrypted package copy.
 *
 * [path] is the app-private cache file reported by [ViewOutcomeV2.openedFile].
 * The viewer refuses any path outside `cache/opened/<packageId>/`, so it can
 * never be pointed at vault storage, the original file, or another app's data.
 */
data class ViewerUi(
    val packageId: String,
    val displayName: String,
    val mimeType: String?,
    val path: String
) {
    companion object {
        /** Builds viewer input from a successful view outcome, or null when no copy was produced. */
        fun fromOutcome(outcome: ViewOutcomeV2): ViewerUi? {
            val opened = outcome.openedFile ?: return null
            return ViewerUi(
                packageId = outcome.meta.id,
                displayName = outcome.meta.displayName,
                mimeType = outcome.meta.mimeType,
                path = opened
            )
        }
    }
}

/**
 * Full-screen, in-app-only file viewer.
 *
 * The composable owns its header, close action and system-back handling, so the
 * host only has to place it above the current screen while a [ViewerUi] is
 * active and pass a close callback. Closing is expected to remove the
 * decrypted cache copy (VaultStoreV2.clearOpenedPackage) and clear the viewer
 * and open-outcome state.
 *
 * Supported renderers: UTF-8 text (bounded), sampled bitmaps with zoom/pan,
 * PdfRenderer pages, audio via MediaPlayer and video via VideoView. Anything
 * else gets a bounded hex dump. There is no WebView, share sheet, or external
 * intent anywhere in this viewer, and text is deliberately not selectable so
 * the viewer offers no clipboard copy-out.
 */
@Composable
fun InAppViewer(
    viewer: ViewerUi,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val kind = remember(viewer.mimeType, viewer.displayName) {
        viewerKind(viewer.mimeType, viewer.displayName)
    }
    val density = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val imageTargetPx = remember(screenWidthDp, density) {
        with(density) { (screenWidthDp.dp.toPx() * 1.5f).toInt() }.coerceIn(720, 1600)
    }
    val state by produceState<ViewerLoad>(
        ViewerLoad.Loading,
        viewer.path,
        viewer.packageId,
        kind,
        imageTargetPx
    ) {
        value = withContext(Dispatchers.IO) { loadViewer(context, viewer, kind, imageTargetPx) }
    }

    LetheBackdrop(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            ViewerHeader(viewer = viewer, kind = kind, onClose = onClose)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (val load = state) {
                    ViewerLoad.Loading -> ViewerMessage(
                        icon = Icons.Rounded.Lock,
                        title = "Opening the decrypted copy",
                        body = "The file is being read inside Lethe. Nothing leaves the app.",
                        busy = true
                    )
                    ViewerLoad.Empty -> ViewerMessage(
                        icon = Icons.Rounded.Description,
                        title = "This file is empty",
                        body = "${viewer.displayName} contains 0 bytes. It stays inside Lethe; there is nothing to display."
                    )
                    is ViewerLoad.Failure -> ViewerMessage(
                        icon = Icons.Rounded.ErrorOutline,
                        title = "Could not show this file",
                        body = load.message,
                        tint = LetheRose,
                        action = {
                            PillButton(
                                text = "Close viewer",
                                onClick = onClose,
                                modifier = Modifier.fillMaxWidth(),
                                minHeight = 48.dp
                            )
                        }
                    )
                    is ViewerLoad.Text -> TextContent(load)
                    is ViewerLoad.Image -> ImageContent(load)
                    is ViewerLoad.Binary -> BinaryContent(load)
                    is ViewerLoad.Pdf -> PdfContent(load.file)
                    is ViewerLoad.Audio -> AudioContent(load.file, viewer.displayName)
                    is ViewerLoad.Video -> VideoContent(load.file)
                }
            }
            ViewerFooter()
        }
    }
}

// ------------------------------------------------------------------ header

@Composable
private fun ViewerHeader(viewer: ViewerUi, kind: ViewerKind, onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val tileShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(tileShape)
                    .background(kindColor(kind).copy(alpha = 0.14f), tileShape)
                    .border(1.dp, kindColor(kind).copy(alpha = 0.24f), tileShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(kindIcon(kind), contentDescription = null, tint = kindColor(kind), modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                SectionLabel("Viewing in Lethe")
                Spacer(Modifier.height(2.dp))
                Text(
                    viewer.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = LetheText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            GlassIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Close viewer and remove decrypted copy",
                onClick = onClose
            )
        }
        Spacer(Modifier.height(8.dp))
        ChipRow(modifier = Modifier.padding(start = 2.dp)) {
            StatusChip(kindLabel(kind), kindColor(kind))
            StatusChip("Stays in Lethe", LetheTeal, icon = Icons.Rounded.Lock)
            Text(
                viewer.mimeType ?: "application/octet-stream",
                style = MaterialTheme.typography.bodySmall,
                color = LetheMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ViewerFooter() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp)
            .glassSurface(shape = RoundedCornerShape(24.dp), elevation = 8.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = LetheTeal, modifier = Modifier.size(14.dp))
        Text(
            "This copy can't be opened in other apps. Closing the viewer removes it from Lethe's cache.",
            style = MaterialTheme.typography.bodySmall,
            color = LetheMuted,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun ViewerMessage(
    icon: ImageVector,
    title: String,
    body: String,
    tint: Color = LetheTeal,
    busy: Boolean = false,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val shape = RoundedCornerShape(24.dp)
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(shape)
                .background(tint.copy(alpha = 0.14f), shape)
                .border(1.dp, tint.copy(alpha = 0.24f), shape),
            contentAlignment = Alignment.Center
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(26.dp), color = tint, strokeWidth = 2.5.dp)
            } else {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = LetheText, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = LetheMuted,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp
        )
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            action()
        }
    }
}

// -------------------------------------------------------------------- text

@Composable
private fun TextContent(content: ViewerLoad.Text) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        if (content.truncated) {
            LetheCard(
                contentPadding = PaddingValues(14.dp),
                containerColor = LetheAmber.copy(alpha = 0.08f),
                borderColor = LetheAmber.copy(alpha = 0.30f)
            ) {
                Text("Large file — showing the beginning", style = MaterialTheme.typography.titleSmall, color = LetheAmber)
                Spacer(Modifier.height(4.dp))
                Text(
                    "This is the first ${formatBytes(content.shownBytes)} of ${formatBytes(content.totalBytes)}. " +
                        "The rest stays on this device and is not displayed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 17.sp
                )
            }
            Spacer(Modifier.height(10.dp))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .glassSurface(shape = RoundedCornerShape(26.dp), elevation = 12.dp)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(18.dp)
            ) {
                items(content.chunks) { chunk ->
                    Text(
                        text = chunk,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        ),
                        color = LetheText
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ------------------------------------------------------------------- image

@Composable
private fun ImageContent(content: ViewerLoad.Image) {
    var scale by remember(content.bitmap) { mutableStateOf(1f) }
    var offset by remember(content.bitmap) { mutableStateOf(Offset.Zero) }
    var container by remember { mutableStateOf(IntSize.Zero) }

    fun maxOffset(forScale: Float): Offset {
        if (container.width <= 0 || container.height <= 0) return Offset.Zero
        val fit = minOf(
            container.width.toFloat() / content.bitmap.width,
            container.height.toFloat() / content.bitmap.height
        )
        val shownWidth = content.bitmap.width * fit * forScale
        val shownHeight = content.bitmap.height * fit * forScale
        return Offset(
            x = ((shownWidth - container.width) / 2f).coerceAtLeast(0f),
            y = ((shownHeight - container.height) / 2f).coerceAtLeast(0f)
        )
    }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val next = (scale * zoomChange).coerceIn(1f, 6f)
        scale = next
        if (next <= 1f) {
            offset = Offset.Zero
        } else {
            val limit = maxOffset(next)
            offset = Offset(
                x = (offset.x + panChange.x).coerceIn(-limit.x, limit.x),
                y = (offset.y + panChange.y).coerceIn(-limit.y, limit.y)
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(26.dp))
                .background(LetheSurface.copy(alpha = 0.72f))
                .onSizeChanged { container = it }
                .pointerInput(content.bitmap) {
                    detectTapGestures(onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                            offset = Offset.Zero
                        }
                    })
                }
                .transformable(state = transformState),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = content.bitmap.asImageBitmap(),
                contentDescription = "Image preview, ${content.sourceWidth} by ${content.sourceHeight} pixels",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${content.sourceWidth} × ${content.sourceHeight} px" +
                        if (content.sampled) " · preview sampled to ${content.bitmap.width} × ${content.bitmap.height} px" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted
                )
                Spacer(Modifier.height(2.dp))
                Text("Pinch to zoom · drag to pan · double-tap to reset", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
            }
            TextButton(
                onClick = { scale = 1f; offset = Offset.Zero },
                enabled = scale > 1f
            ) {
                Text("Reset zoom", color = if (scale > 1f) LetheBlue else LetheMuted)
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

// --------------------------------------------------------------------- PDF

@Composable
private fun PdfContent(file: File) {
    val session = remember(file.absolutePath) { PdfSession(file) }
    var pageCount by remember(session) { mutableStateOf(0) }
    var openError by remember(session) { mutableStateOf<String?>(null) }
    var pageIndex by rememberSaveable(file.absolutePath) { mutableStateOf(0) }
    var bitmap by remember(session) { mutableStateOf<Bitmap?>(null) }
    var rendering by remember(session) { mutableStateOf(true) }
    var renderError by remember(session) { mutableStateOf<String?>(null) }
    val density = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val targetWidthPx = remember(screenWidthDp, density) {
        with(density) { (screenWidthDp.dp.toPx() * 1.6f).toInt() }.coerceIn(720, 1600)
    }

    DisposableEffect(session) {
        onDispose { session.dispose() }
    }
    LaunchedEffect(session) {
        val result = withContext(session.dispatcher) { runCatching { session.open() } }
        result.fold(
            onSuccess = { count ->
                pageCount = count
                openError = null
            },
            onFailure = { error ->
                openError = error.message ?: "This PDF could not be opened."
            }
        )
    }
    LaunchedEffect(session, pageCount, pageIndex, targetWidthPx) {
        if (pageCount <= 0) return@LaunchedEffect
        rendering = true
        val index = pageIndex.coerceIn(0, pageCount - 1)
        val result = withContext(session.dispatcher) {
            runCatching { session.render(index, targetWidthPx) }
        }
        result.fold(
            onSuccess = { page ->
                bitmap = page
                renderError = null
            },
            onFailure = { error ->
                renderError = error.message ?: "This page could not be rendered."
            }
        )
        rendering = false
    }

    val shownError = openError
    if (shownError != null) {
        ViewerMessage(
            icon = Icons.Rounded.ErrorOutline,
            title = "This PDF could not be opened",
            body = shownError,
            tint = LetheRose
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            GlassIconButton(
                icon = Icons.Rounded.ChevronLeft,
                contentDescription = "Previous page",
                onClick = { if (pageIndex > 0) pageIndex -= 1 },
                enabled = pageCount > 0 && pageIndex > 0,
                tint = LetheText
            )
            Text(
                if (pageCount > 0) "Page ${pageIndex.coerceIn(0, pageCount - 1) + 1} of $pageCount" else "Opening PDF…",
                style = MaterialTheme.typography.labelLarge,
                color = LetheText
            )
            GlassIconButton(
                icon = Icons.Rounded.ChevronRight,
                contentDescription = "Next page",
                onClick = { if (pageCount > 0 && pageIndex < pageCount - 1) pageIndex += 1 },
                enabled = pageCount > 0 && pageIndex < pageCount - 1,
                tint = LetheText
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(26.dp))
                .background(LetheSurface.copy(alpha = 0.72f))
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            val page = bitmap
            val pageError = renderError
            when {
                page != null -> Image(
                    bitmap = page.asImageBitmap(),
                    contentDescription = "PDF page ${pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) + 1} of $pageCount",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth()
                )
                pageError != null -> Text(
                    pageError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LetheRose,
                    modifier = Modifier.padding(20.dp)
                )
                else -> CircularProgressIndicator(
                    modifier = Modifier.padding(top = 48.dp).size(28.dp),
                    color = LetheBlue,
                    strokeWidth = 2.5.dp
                )
            }
            if (rendering && page != null) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(top = 12.dp).size(22.dp),
                    color = LetheBlue,
                    strokeWidth = 2.dp
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * PdfRenderer wrapper whose open/render/close calls all run on one private
 * thread. PdfRenderer is not thread-safe, and the viewer may cancel a render
 * when the page changes, so serialising every call avoids concurrent access.
 */
private class PdfSession(private val file: File) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "lethe-pdf-render").apply { isDaemon = true }
    }
    val dispatcher = executor.asCoroutineDispatcher()
    private var descriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null

    fun open(): Int {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor = pfd
        val opened = PdfRenderer(pfd)
        renderer = opened
        return opened.pageCount
    }

    fun render(index: Int, targetWidth: Int): Bitmap {
        val active = renderer ?: throw IllegalStateException("The PDF is no longer open.")
        val page = active.openPage(index)
        try {
            val aspect = page.height.toFloat() / page.width.toFloat()
            var width = targetWidth.coerceIn(320, 1600)
            var height = (width * aspect).toInt().coerceAtLeast(1)
            if (height > 4096) {
                height = 4096
                width = (height / aspect).toInt().coerceAtLeast(1)
            }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        } finally {
            page.close()
        }
    }

    fun dispose() {
        // Queue the close behind any in-flight render, then let the worker exit.
        executor.execute {
            runCatching { renderer?.close() }
            runCatching { descriptor?.close() }
            renderer = null
            descriptor = null
        }
        executor.shutdown()
    }
}

// ------------------------------------------------------------------- audio

@Composable
private fun AudioContent(file: File, displayName: String) {
    val player = remember(file.absolutePath) { runCatching { MediaPlayer() }.getOrNull() }
    var prepared by remember(file.absolutePath) { mutableStateOf(false) }
    var playing by remember(file.absolutePath) { mutableStateOf(false) }
    var durationMs by remember(file.absolutePath) { mutableStateOf(0) }
    var positionMs by remember(file.absolutePath) { mutableStateOf(0) }
    var dragging by remember(file.absolutePath) { mutableStateOf(false) }
    var error by remember(file.absolutePath) { mutableStateOf<String?>(null) }

    DisposableEffect(player, file.absolutePath) {
        if (player != null) {
            try {
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                player.setDataSource(file.absolutePath)
                player.setOnPreparedListener { mp ->
                    prepared = true
                    durationMs = runCatching { mp.duration }.getOrDefault(0).coerceAtLeast(0)
                }
                player.setOnCompletionListener { mp ->
                    playing = false
                    positionMs = 0
                    runCatching { mp.seekTo(0) }
                }
                player.setOnErrorListener { _, what, extra ->
                    error = "Playback failed (code $what, extra $extra). The file stays inside Lethe."
                    playing = false
                    true
                }
                player.prepareAsync()
            } catch (e: Exception) {
                error = e.message ?: "This audio file could not be opened."
            }
        } else {
            error = "Audio playback is not available on this device."
        }
        onDispose {
            if (player != null) {
                runCatching { if (player.isPlaying) player.pause() }
                runCatching { player.reset() }
                runCatching { player.release() }
            }
        }
    }

    LaunchedEffect(player, playing) {
        while (playing && player != null) {
            if (!dragging) {
                positionMs = runCatching { player.currentPosition }.getOrDefault(positionMs)
            }
            delay(200)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val tileShape = RoundedCornerShape(32.dp)
        Box(
            modifier = Modifier
                .size(104.dp)
                .clip(tileShape)
                .background(LetheBlue.copy(alpha = 0.14f), tileShape)
                .border(1.dp, LetheBlue.copy(alpha = 0.24f), tileShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = LetheBlue, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(
            displayName,
            style = MaterialTheme.typography.titleLarge,
            color = LetheText,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text("Audio · plays inside Lethe only", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
        Spacer(Modifier.height(22.dp))
        val failure = error
        if (failure != null) {
            GlassNotice(text = failure, tint = LetheRose, icon = Icons.Rounded.ErrorOutline)
        } else {
            val duration = durationMs.coerceAtLeast(0)
            Slider(
                value = positionMs.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()),
                onValueChange = {
                    dragging = true
                    positionMs = it.toInt()
                },
                onValueChangeFinished = {
                    dragging = false
                    runCatching { player?.seekTo(positionMs) }
                },
                enabled = prepared && duration > 0,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatDuration(positionMs), style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                Text(formatDuration(duration), style = MaterialTheme.typography.bodySmall, color = LetheMuted)
            }
            Spacer(Modifier.height(12.dp))
            PillButton(
                text = if (playing) "Pause" else "Play",
                onClick = {
                    val mp = player
                    if (mp != null && prepared) {
                        if (playing) {
                            runCatching { mp.pause() }
                            playing = false
                            positionMs = runCatching { mp.currentPosition }.getOrDefault(positionMs)
                        } else {
                            runCatching {
                                if (durationMs > 0 && positionMs >= durationMs) mp.seekTo(0)
                                mp.start()
                            }.onSuccess {
                                playing = true
                            }.onFailure {
                                error = it.message ?: "Playback could not start."
                            }
                        }
                    }
                },
                icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                enabled = prepared && player != null,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 50.dp
            )
            if (!prepared) {
                Spacer(Modifier.height(8.dp))
                Text("Preparing audio…", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
            }
        }
    }
}

// ------------------------------------------------------------------- video

@Composable
private fun VideoContent(file: File) {
    var playing by remember(file.absolutePath) { mutableStateOf(false) }
    var prepared by remember(file.absolutePath) { mutableStateOf(false) }
    var error by remember(file.absolutePath) { mutableStateOf<String?>(null) }
    var videoView by remember(file.absolutePath) { mutableStateOf<VideoView?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(26.dp))
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoPath(file.absolutePath)
                        setMediaController(MediaController(ctx).also { controller -> controller.setAnchorView(this) })
                        setOnPreparedListener { mp ->
                            prepared = true
                            error = null
                            mp.setOnVideoSizeChangedListener { _, _, _ -> }
                        }
                        setOnCompletionListener {
                            playing = false
                        }
                        setOnErrorListener { _, what, extra ->
                            error = "Playback failed (code $what, extra $extra). The file stays inside Lethe."
                            playing = false
                            true
                        }
                        videoView = this
                    }
                },
                onRelease = { view ->
                    runCatching { view.stopPlayback() }
                    videoView = null
                },
                modifier = Modifier.fillMaxSize()
            )
            val failure = error
            if (failure != null) {
                Box(
                    modifier = Modifier.fillMaxSize().background(LetheSurface.copy(alpha = 0.94f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        failure,
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PillButton(
                text = if (playing) "Pause" else "Play",
                onClick = {
                    val view = videoView
                    if (view != null) {
                        if (view.isPlaying) {
                            view.pause()
                            playing = false
                        } else {
                            view.start()
                            playing = true
                        }
                    }
                },
                icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                style = PillButtonStyle.Glass,
                enabled = prepared && error == null && videoView != null,
                minHeight = 48.dp,
                horizontalPadding = 16.dp
            )
            Text(
                "Video plays inside Lethe only. Tap the video for scrubbing controls.",
                style = MaterialTheme.typography.bodySmall,
                color = LetheMuted,
                modifier = Modifier.weight(1f),
                lineHeight = 17.sp
            )
        }
    }
}

// ------------------------------------------------------------------ binary

@Composable
private fun BinaryContent(content: ViewerLoad.Binary) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        LetheCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Icon(Icons.AutoMirrored.Rounded.InsertDriveFile, contentDescription = null, tint = LetheMuted, modifier = Modifier.size(18.dp))
                Text("No in-app preview for this file type", style = MaterialTheme.typography.titleSmall, color = LetheText)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "The file stays inside Lethe. Nothing was opened in another app, and this viewer has no share or export action. " +
                    "A bounded hex preview is shown below.",
                style = MaterialTheme.typography.bodySmall,
                color = LetheMuted,
                lineHeight = 18.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Showing ${formatBytes(content.shownBytes)} of ${formatBytes(content.totalBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = LetheBlue
            )
        }
        Spacer(Modifier.height(10.dp))
        val wellShape = RoundedCornerShape(26.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(wellShape)
            .background(LetheWell, wellShape)
            .border(1.dp, LetheGlassBorderSoft, wellShape)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    content.hex,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    ),
                    color = LetheText
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ------------------------------------------------------------ load / decode

private const val MAX_TEXT_BYTES = 200 * 1024
private const val HEX_PREVIEW_BYTES = 4096
private const val MAX_IMAGE_EDGE_PX = 1920
private const val OPENED_SCOPE_MESSAGE = "This viewer only opens LETHE's app-private decrypted copy."

private enum class ViewerKind { TEXT, IMAGE, PDF, AUDIO, VIDEO, BINARY }

private sealed interface ViewerLoad {
    data object Loading : ViewerLoad
    data object Empty : ViewerLoad
    data class Text(
        val text: String,
        val chunks: List<String>,
        val truncated: Boolean,
        val shownBytes: Long,
        val totalBytes: Long
    ) : ViewerLoad

    data class Image(
        val bitmap: Bitmap,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val sampled: Boolean
    ) : ViewerLoad

    data class Binary(val hex: String, val shownBytes: Long, val totalBytes: Long) : ViewerLoad
    data class Pdf(val file: File) : ViewerLoad
    data class Audio(val file: File) : ViewerLoad
    data class Video(val file: File) : ViewerLoad
    data class Failure(val message: String) : ViewerLoad
}

private val PACKAGE_ID_PATTERN = Regex("^[A-Za-z0-9._-]{1,80}$")

private val TEXT_MIME_TYPES = setOf(
    "application/json",
    "application/xml",
    "application/csv",
    "application/markdown",
    "application/x-markdown",
    "application/javascript",
    "application/x-javascript",
    "application/x-yaml",
    "application/yaml",
    "application/toml",
    "application/x-ndjson",
    "application/ld+json",
    "application/sql",
    "application/x-sh",
    "application/x-tex"
)

private val TEXT_EXTENSIONS = setOf(
    "txt", "text", "md", "markdown", "json", "jsonl", "ndjson", "xml", "csv", "tsv", "log",
    "yaml", "yml", "ini", "conf", "cfg", "toml", "properties", "js", "mjs", "cjs", "ts", "tsx",
    "jsx", "kt", "kts", "java", "py", "rb", "go", "rs", "c", "h", "cpp", "hpp", "cs", "sh",
    "bat", "ps1", "html", "htm", "css", "scss", "sql", "gradle", "tex", "srt", "vtt"
)

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif")
private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "ogg", "oga", "opus", "flac", "mid", "midi", "amr")
private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "mkv", "webm", "3gp", "3g2", "mov", "avi", "ts")

private fun viewerKind(mimeType: String?, fileName: String): ViewerKind {
    val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
    val extension = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    return when {
        mime == "application/pdf" -> ViewerKind.PDF
        mime.startsWith("image/") && mime != "image/svg+xml" -> ViewerKind.IMAGE
        mime.startsWith("audio/") -> ViewerKind.AUDIO
        mime.startsWith("video/") -> ViewerKind.VIDEO
        mime.startsWith("text/") ||
            mime in TEXT_MIME_TYPES ||
            mime.endsWith("+json") ||
            mime.endsWith("+xml") -> ViewerKind.TEXT
        mime.isEmpty() || mime == "application/octet-stream" -> when (extension) {
            "pdf" -> ViewerKind.PDF
            in IMAGE_EXTENSIONS -> ViewerKind.IMAGE
            in AUDIO_EXTENSIONS -> ViewerKind.AUDIO
            in VIDEO_EXTENSIONS -> ViewerKind.VIDEO
            in TEXT_EXTENSIONS -> ViewerKind.TEXT
            else -> ViewerKind.BINARY
        }
        else -> ViewerKind.BINARY
    }
}

private fun kindLabel(kind: ViewerKind): String = when (kind) {
    ViewerKind.TEXT -> "Text"
    ViewerKind.IMAGE -> "Image"
    ViewerKind.PDF -> "PDF"
    ViewerKind.AUDIO -> "Audio"
    ViewerKind.VIDEO -> "Video"
    ViewerKind.BINARY -> "Binary"
}

private fun kindColor(kind: ViewerKind): Color = when (kind) {
    ViewerKind.TEXT -> LetheBlue
    ViewerKind.IMAGE -> LetheTeal
    ViewerKind.PDF -> LetheAmber
    ViewerKind.AUDIO -> LetheBlue
    ViewerKind.VIDEO -> LetheBlue
    ViewerKind.BINARY -> LetheMuted
}

private fun kindIcon(kind: ViewerKind): ImageVector = when (kind) {
    ViewerKind.TEXT -> Icons.Rounded.Description
    ViewerKind.IMAGE -> Icons.Rounded.Photo
    ViewerKind.PDF -> Icons.Rounded.PictureAsPdf
    ViewerKind.AUDIO -> Icons.Rounded.MusicNote
    ViewerKind.VIDEO -> Icons.Rounded.Videocam
    ViewerKind.BINARY -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

/**
 * Resolves [ViewerUi.path] only when it is a regular file directly inside
 * `cache/opened/<packageId>/`. The canonical-path check rejects `..`, symlinks
 * and any path that points at vault ciphertext or elsewhere in app storage.
 */
private fun resolveOpenedFile(context: Context, viewer: ViewerUi): File {
    if (!PACKAGE_ID_PATTERN.matches(viewer.packageId)) {
        throw SecurityException("The package reference is not valid.")
    }
    val openedRoot = File(context.cacheDir, "opened").canonicalFile
    val packageDir = File(openedRoot, viewer.packageId).canonicalFile
    if (packageDir.parentFile != openedRoot) throw SecurityException(OPENED_SCOPE_MESSAGE)
    val file = File(viewer.path).canonicalFile
    if (!file.path.startsWith(packageDir.path + File.separator)) throw SecurityException(OPENED_SCOPE_MESSAGE)
    if (!file.isFile) {
        throw IOException(
            "The decrypted copy is no longer available. Close the viewer and open the package again if a view remains."
        )
    }
    return file
}

private fun loadViewer(
    context: Context,
    viewer: ViewerUi,
    kind: ViewerKind,
    imageTargetPx: Int
): ViewerLoad {
    return try {
        val file = resolveOpenedFile(context, viewer)
        val total = file.length()
        if (total == 0L) return ViewerLoad.Empty
        when (kind) {
            ViewerKind.TEXT -> readTextPreview(file)
            ViewerKind.IMAGE -> decodeImage(file, imageTargetPx)
            ViewerKind.PDF -> ViewerLoad.Pdf(file)
            ViewerKind.AUDIO -> ViewerLoad.Audio(file)
            ViewerKind.VIDEO -> ViewerLoad.Video(file)
            ViewerKind.BINARY -> {
                val head = readHead(file, HEX_PREVIEW_BYTES)
                ViewerLoad.Binary(hexDump(head), head.size.toLong(), total)
            }
        }
    } catch (e: SecurityException) {
        ViewerLoad.Failure(e.message ?: OPENED_SCOPE_MESSAGE)
    } catch (e: OutOfMemoryError) {
        ViewerLoad.Failure(
            "This file is too large to preview on this device. It stays inside LETHE; close the viewer and open the package again if a view remains."
        )
    } catch (e: Exception) {
        ViewerLoad.Failure(e.message ?: "The decrypted copy could not be read.")
    }
}

private fun readHead(file: File, maxBytes: Int): ByteArray {
    val length = minOf(file.length(), maxBytes.toLong()).toInt().coerceAtLeast(0)
    val buffer = ByteArray(length)
    var read = 0
    file.inputStream().use { input ->
        while (read < length) {
            val count = input.read(buffer, read, length - read)
            if (count < 0) break
            read += count
        }
    }
    return if (read == length) buffer else buffer.copyOf(read)
}

private fun looksBinary(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    var suspicious = 0
    for (byte in bytes) {
        val value = byte.toInt() and 0xFF
        if (value == 0) return true
        if (value < 0x09 || (value in 0x0E..0x1F) || value == 0x7F) suspicious++
    }
    return suspicious > bytes.size / 20
}

private fun readTextPreview(file: File): ViewerLoad {
    val total = file.length()
    val head = readHead(file, MAX_TEXT_BYTES)
    val truncated = total > head.size
    if (looksBinary(head)) {
        val dump = readHead(file, HEX_PREVIEW_BYTES)
        return ViewerLoad.Binary(hexDump(dump), dump.size.toLong(), total)
    }
    var text = String(head, Charsets.UTF_8)
    // A byte-bounded read may cut a multi-byte UTF-8 sequence in half.
    if (truncated) text = text.trimEnd('\uFFFD')
    if (text.isEmpty()) {
        val dump = readHead(file, HEX_PREVIEW_BYTES)
        return ViewerLoad.Binary(hexDump(dump), dump.size.toLong(), total)
    }
    return ViewerLoad.Text(
        text = text,
        chunks = chunkForDisplay(text),
        truncated = truncated,
        shownBytes = head.size.toLong(),
        totalBytes = total
    )
}

/** Splits long text into LazyColumn-friendly pieces, preferring line boundaries. */
private fun chunkForDisplay(text: String, maxChars: Int = 8000): List<String> {
    if (text.length <= maxChars) return listOf(text)
    val chunks = ArrayList<String>((text.length / maxChars) + 1)
    var start = 0
    while (start < text.length) {
        var end = minOf(start + maxChars, text.length)
        if (end < text.length) {
            val newline = text.lastIndexOf('\n', end - 1)
            if (newline > start + maxChars / 2) end = newline + 1
        }
        chunks += text.substring(start, end)
        start = end
    }
    return chunks
}

private fun hexDump(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    val out = StringBuilder(bytes.size * 4)
    var offset = 0
    while (offset < bytes.size) {
        val count = minOf(16, bytes.size - offset)
        out.append(String.format(Locale.US, "%08x  ", offset))
        for (i in 0 until 16) {
            if (i < count) {
                out.append(String.format(Locale.US, "%02x ", bytes[offset + i].toInt() and 0xFF))
            } else {
                out.append("   ")
            }
            if (i == 7) out.append(' ')
        }
        out.append(" |")
        for (i in 0 until count) {
            val value = bytes[offset + i].toInt() and 0xFF
            out.append(if (value in 0x20..0x7E) value.toChar() else '.')
        }
        out.append("|\n")
        offset += count
    }
    return out.toString().trimEnd('\n')
}

private fun decodeImage(file: File, targetPx: Int): ViewerLoad.Image {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    val width = bounds.outWidth
    val height = bounds.outHeight
    if (width <= 0 || height <= 0) throw IOException("This image could not be decoded on this device.")
    var sample = 1
    while (width / (sample * 2) >= targetPx && height / (sample * 2) >= targetPx) sample *= 2
    while (maxOf(width, height) / sample > MAX_IMAGE_EDGE_PX) sample *= 2
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bitmap = BitmapFactory.decodeFile(file.absolutePath, options)
        ?: throw IOException("This image could not be decoded on this device.")
    return ViewerLoad.Image(
        bitmap = bitmap,
        sourceWidth = width,
        sourceHeight = height,
        sampled = bitmap.width < width || bitmap.height < height
    )
}

private fun formatDuration(ms: Int): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}
