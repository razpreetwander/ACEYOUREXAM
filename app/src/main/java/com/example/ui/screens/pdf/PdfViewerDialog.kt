package com.example.ui.screens.pdf

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Clean, continuous in-app PDF reader with seamless page flow, pinch-to-zoom, 2D pan,
 * double-tap zoom, top-right page number pill, and tappable embedded PDF link buttons
 * (e.g. Instagram / YouTube footer links).
 */
@Composable
fun PdfViewerDialog(
    pdfUrl: String,
    title: String,
    isDownloadable: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp.dp
    val screenWidthPx = with(LocalDensity.current) { screenWidthDp.roundToPx() }

    val engine = remember(pdfUrl) { PdfRenderEngine(context, pdfUrl) }
    DisposableEffect(engine) {
        onDispose { engine.close() }
    }

    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var totalPages by remember { mutableIntStateOf(0) }
    var pageLinks by remember { mutableStateOf<Map<Int, List<PdfPageLinkRect>>>(emptyMap()) }

    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var viewportWidthPx by remember { mutableFloatStateOf(screenWidthPx.toFloat().coerceAtLeast(1f)) }

    fun loadPdf() {
        isLoading = true
        errorMessage = null
        coroutineScope.launch {
            val result = engine.loadAndInit()
            result.fold(
                onSuccess = { count ->
                    totalPages = count
                    isLoading = false
                    val localFile = engine.getLocalPdfFile()
                    if (localFile != null) {
                        pageLinks = withContext(Dispatchers.IO) {
                            PdfLinkExtractor.extractLinksByPage(localFile)
                        }
                    }
                },
                onFailure = { err ->
                    errorMessage = err.localizedMessage ?: "Failed to open PDF"
                    isLoading = false
                }
            )
        }
    }

    LaunchedEffect(pdfUrl) {
        loadPdf()
    }

    val listState = rememberLazyListState()
    val currentVisiblePage by remember {
        derivedStateOf {
            if (totalPages > 0) (listState.firstVisibleItemIndex + 1).coerceIn(1, totalPages) else 1
        }
    }

    // Crisp bitmap bucket so zooming in stays sharp without re-rendering on every pinch frame
    val targetRenderWidthPx = remember(zoomScale, screenWidthPx) {
        if (zoomScale > 1.35f) (screenWidthPx * 2.2f).toInt().coerceIn(1080, 2600)
        else (screenWidthPx * 1.35f).toInt().coerceIn(960, 1800)
    }

    fun openExternalUri(rawUri: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUri)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler { onDismiss() }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = Color.White
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Minimal clean Top Bar (Back + Title; no Save icon unless explicitly downloadable)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White,
                    shadowElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFF0F172A)
                            )
                        }
                        Text(
                            text = title.ifBlank { "Notes" },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color(0xFF0F172A),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        )
                        if (isDownloadable) {
                            IconButton(onClick = {
                                PdfDownloadHelper.downloadPdfToStorage(context, pdfUrl, title)
                            }) {
                                Icon(
                                    imageVector = Icons.Default.CloudDownload,
                                    contentDescription = "Download PDF",
                                    tint = Color(0xFF10B981)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 0.8.dp)

                // Continuous Document Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.White)
                        .onSizeChanged { size ->
                            if (size.width > 0) viewportWidthPx = size.width.toFloat()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(40.dp),
                                    strokeWidth = 3.dp,
                                    color = Color(0xFF16A34A)
                                )
                                Text(
                                    text = "Opening PDF...",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = Color(0xFF334155)
                                )
                            }
                        }

                        errorMessage != null -> {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White)
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = null,
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Text(
                                        text = "Unable to Open Document",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Color(0xFFEF4444)
                                    )
                                    Text(
                                        text = errorMessage ?: "Unknown error",
                                        fontSize = 12.sp,
                                        color = Color(0xFF475569)
                                    )
                                    Button(
                                        onClick = { loadPdf() },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry")
                                    }
                                }
                            }
                        }

                        totalPages > 0 -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        val touchSlop = viewConfiguration.touchSlop
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                            var totalDragX = 0f
                                            var totalDragY = 0f
                                            var isPanDragging = false
                                            do {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                val pressed = event.changes.filter { it.pressed }
                                                if (pressed.size >= 2) {
                                                    val zoomChange = event.calculateZoom()
                                                    if (abs(zoomChange - 1f) > 0.002f) {
                                                        val newScale = (zoomScale * zoomChange).coerceIn(1.0f, 3.5f)
                                                        zoomScale = newScale
                                                        val maxPanX = viewportWidthPx * (newScale - 1f) / 2f
                                                        panX = if (newScale <= 1.02f) 0f else panX.coerceIn(-maxPanX, maxPanX)
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                } else if (pressed.size == 1 && zoomScale > 1.03f) {
                                                    val change = pressed.first()
                                                    val delta = change.positionChange()
                                                    totalDragX += delta.x
                                                    totalDragY += delta.y
                                                    if (!isPanDragging && (abs(totalDragX) > touchSlop || abs(totalDragY) > touchSlop)) {
                                                        isPanDragging = true
                                                    }
                                                    if (isPanDragging && (abs(delta.x) > 0.5f || abs(delta.y) > 0.5f)) {
                                                        val maxPanX = viewportWidthPx * (zoomScale - 1f) / 2f
                                                        panX = (panX + delta.x).coerceIn(-maxPanX, maxPanX)
                                                        if (abs(delta.y) > 0.5f) {
                                                            listState.dispatchRawDelta(-delta.y / zoomScale)
                                                        }
                                                        change.consume()
                                                    }
                                                }
                                            } while (event.changes.any { it.pressed })
                                        }
                                    }
                            ) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = zoomScale
                                            scaleY = zoomScale
                                            translationX = panX
                                        },
                                    verticalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    items(totalPages, key = { it }) { pageIndex ->
                                        PdfContinuousPageItem(
                                            pageIndex = pageIndex,
                                            engine = engine,
                                            renderWidthPx = targetRenderWidthPx,
                                            links = pageLinks[pageIndex].orEmpty(),
                                            onOpenLink = ::openExternalUri,
                                            onDoubleTap = {
                                                if (zoomScale > 1.15f) {
                                                    zoomScale = 1.0f
                                                    panX = 0f
                                                } else {
                                                    zoomScale = 2.0f
                                                }
                                            }
                                        )
                                        if (pageIndex < totalPages - 1) {
                                            HorizontalDivider(
                                                color = Color(0xFFE2E8F0),
                                                thickness = 1.dp
                                            )
                                        }
                                    }
                                }

                                // Top-Right Floating Page Number Pill matching standard viewer
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 12.dp, end = 14.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF475569).copy(alpha = 0.72f)
                                ) {
                                    Text(
                                        text = "$currentVisiblePage",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfContinuousPageItem(
    pageIndex: Int,
    engine: PdfRenderEngine,
    renderWidthPx: Int,
    links: List<PdfPageLinkRect>,
    onOpenLink: (String) -> Unit,
    onDoubleTap: () -> Unit
) {
    var pageBitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    var pageSizePx by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(pageIndex, renderWidthPx) {
        val bmp = engine.renderPage(pageIndex, renderWidthPx)
        if (bmp != null) {
            pageBitmap = bmp
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .background(Color.White)
            .onSizeChanged { pageSizePx = it }
            .pointerInput(pageIndex, links, pageSizePx) {
                detectTapGestures(
                    onDoubleTap = { onDoubleTap() },
                    onTap = { tapOffset ->
                        if (links.isNotEmpty() && pageSizePx.width > 0 && pageSizePx.height > 0) {
                            val nx = tapOffset.x / pageSizePx.width.toFloat()
                            val ny = tapOffset.y / pageSizePx.height.toFloat()
                            val hit = links.firstOrNull { link ->
                                nx in (link.leftFraction - 0.025f)..(link.rightFraction + 0.025f) &&
                                    ny in (link.topFraction - 0.025f)..(link.bottomFraction + 0.025f)
                            }
                            if (hit != null) {
                                onOpenLink(hit.uri)
                            }
                        }
                    }
                )
            }
    ) {
        val bmp = pageBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f / 1.414f)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = Color(0xFF94A3B8)
                )
            }
        }
    }
}
