package com.example.ui.screens.pdf

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

@Composable
fun PdfViewerDialog(
    pdfUrl: String,
    title: String,
    isDownloadable: Boolean = true,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp.dp
    val screenWidthPx = with(LocalDensity.current) { screenWidthDp.roundToPx() }

    val engine = remember(pdfUrl) { PdfRenderEngine(context, pdfUrl) }
    DisposableEffect(engine) {
        onDispose {
            engine.close()
        }
    }

    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var totalPages by remember { mutableIntStateOf(0) }
    var isNightMode by remember { mutableStateOf(false) }

    // Global Document-Level Zoom (applies uniformly to the entire document)
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var showJumpDialog by remember { mutableStateOf(false) }

    fun loadPdf() {
        isLoading = true
        errorMessage = null
        coroutineScope.launch {
            val result = engine.loadAndInit()
            result.fold(
                onSuccess = { count ->
                    totalPages = count
                    isLoading = false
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
    val horizontalScrollState = rememberScrollState()

    val currentVisiblePage by remember {
        derivedStateOf {
            if (totalPages > 0) (listState.firstVisibleItemIndex + 1).coerceIn(1, totalPages) else 1
        }
    }

    // Dynamic width for zoomed document
    val calculatedPageWidth = if (zoomScale > 1.05f) {
        (screenWidthDp * zoomScale)
    } else {
        (screenWidthDp - 16.dp).coerceAtLeast(280.dp)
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
            color = if (isNightMode) Color(0xFF0F172A) else MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
            ) {
                // Top App Bar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    tonalElevation = 3.dp,
                    shadowElevation = 4.dp,
                    color = if (isNightMode) Color(0xFF1E293B) else MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = if (isNightMode) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Column {
                                Text(
                                    text = title.ifBlank { "Study Notes PDF" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isNightMode) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (totalPages > 0) "Page $currentVisiblePage of $totalPages • Study Notes" else "Loading...",
                                    fontSize = 11.sp,
                                    color = if (isNightMode) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Night Mode toggle
                            IconButton(onClick = { isNightMode = !isNightMode }) {
                                Icon(
                                    imageVector = if (isNightMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = "Toggle Night Mode",
                                    tint = if (isNightMode) Color(0xFFFBBF24) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Download Button (Only visible if admin allowed downloading!)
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
                            } else {
                                // Protected badge hint
                                Box(
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFFEF4444).copy(alpha = 0.15f))
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "Protected",
                                            fontSize = 10.sp,
                                            color = Color(0xFFEF4444),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = if (isNightMode) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                // Content View
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(if (isNightMode) Color(0xFF0F172A) else Color(0xFFE2E8F0)),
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
                                    modifier = Modifier.size(44.dp),
                                    strokeWidth = 3.5.dp,
                                    color = Color(0xFF0284C7)
                                )
                                Text(
                                    text = "Loading Study Notes...",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (isNightMode) Color.White else Color(0xFF1E293B)
                                )
                                val isOfflineAssetPdf = pdfUrl.startsWith("file:///android_asset/") || pdfUrl.startsWith("asset://")
                                Text(
                                    text = if (isOfflineAssetPdf) "Preparing offline PDF pages..." else "Retrieving pages from Cloud Storage...",
                                    fontSize = 12.sp,
                                    color = if (isNightMode) Color(0xFF94A3B8) else Color(0xFF64748B)
                                )
                            }
                        }

                        errorMessage != null -> {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isNightMode) Color(0xFF1E293B) else Color.White
                                ),
                                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f))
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
                                        modifier = Modifier.size(48.dp)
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
                                        color = if (isNightMode) Color(0xFFCBD5E1) else Color(0xFF475569)
                                    )

                                    if (errorMessage?.contains("ACL", ignoreCase = true) == true) {
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "Notice: Document delivery is restricted on host server. Please contact admin or verify server security settings.",
                                                fontSize = 11.sp,
                                                color = Color(0xFF92400E),
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = { loadPdf() },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry")
                                    }
                                }
                            }
                        }

                        totalPages > 0 -> {
                            // Main Scrollable Document Area with Natural Vertical Scroll + Horizontal Pan when Zoomed
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .horizontalScroll(
                                        state = horizontalScrollState,
                                        enabled = zoomScale > 1.05f
                                    ),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .width(calculatedPageWidth)
                                        .fillMaxHeight()
                                        .padding(
                                            horizontal = if (zoomScale > 1.05f) 4.dp else 8.dp,
                                            vertical = 8.dp
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    items(totalPages, key = { it }) { pageIndex ->
                                        PdfPageItem(
                                            pageIndex = pageIndex,
                                            engine = engine,
                                            renderWidthPx = (screenWidthPx * zoomScale).toInt().coerceIn(720, 2400),
                                            pageWidthDp = calculatedPageWidth,
                                            isNightMode = isNightMode,
                                            onDoubleTap = {
                                                zoomScale = if (zoomScale > 1.15f) 1.0f else 1.75f
                                            }
                                        )
                                    }
                                    item {
                                        // Clearance space for floating controls bar
                                        Spacer(modifier = Modifier.height(84.dp))
                                    }
                                }
                            }

                            // Modern Floating Pill Control Bar (Navigation + Zoom)
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 16.dp)
                                    .clip(RoundedCornerShape(30.dp)),
                                shape = RoundedCornerShape(30.dp),
                                color = if (isNightMode) Color(0xFF1E293B).copy(alpha = 0.95f) else Color.White.copy(alpha = 0.95f),
                                tonalElevation = 6.dp,
                                shadowElevation = 10.dp,
                                border = BorderStroke(1.dp, if (isNightMode) Color(0xFF334155) else Color(0xFFCBD5E1))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    // Previous Page [<]
                                    IconButton(
                                        onClick = {
                                            if (currentVisiblePage > 1) {
                                                coroutineScope.launch {
                                                    listState.animateScrollToItem(currentVisiblePage - 2)
                                                }
                                            }
                                        },
                                        enabled = currentVisiblePage > 1,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Previous Page",
                                            tint = if (currentVisiblePage > 1) (if (isNightMode) Color.White else Color(0xFF0F172A)) else Color.Gray.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    // Page Number Display / Tap to Jump
                                    Surface(
                                        color = if (isNightMode) Color(0xFF334155) else Color(0xFFF1F5F9),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { showJumpDialog = true }
                                    ) {
                                        Text(
                                            text = "$currentVisiblePage / $totalPages",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp,
                                            color = if (isNightMode) Color.White else Color(0xFF0F172A),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }

                                    // Next Page [>]
                                    IconButton(
                                        onClick = {
                                            if (currentVisiblePage < totalPages) {
                                                coroutineScope.launch {
                                                    listState.animateScrollToItem(currentVisiblePage)
                                                }
                                            }
                                        },
                                        enabled = currentVisiblePage < totalPages,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Next Page",
                                            tint = if (currentVisiblePage < totalPages) (if (isNightMode) Color.White else Color(0xFF0F172A)) else Color.Gray.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    // Divider
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 4.dp)
                                            .width(1.dp)
                                            .height(20.dp)
                                            .background(if (isNightMode) Color(0xFF475569) else Color(0xFFCBD5E1))
                                    )

                                    // Zoom Out [-]
                                    IconButton(
                                        onClick = {
                                            zoomScale = (zoomScale - 0.25f).coerceAtLeast(1.0f)
                                        },
                                        enabled = zoomScale > 1.0f,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Remove,
                                            contentDescription = "Zoom Out",
                                            tint = if (zoomScale > 1.0f) (if (isNightMode) Color.White else Color(0xFF0F172A)) else Color.Gray.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    // Zoom Percentage / Reset to 100%
                                    Surface(
                                        color = if (zoomScale > 1.05f) Color(0xFF0284C7).copy(alpha = 0.15f) else (if (isNightMode) Color(0xFF334155) else Color(0xFFF1F5F9)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                zoomScale = if (zoomScale > 1.05f) 1.0f else 1.5f
                                            }
                                    ) {
                                        Text(
                                            text = "${(zoomScale * 100).toInt()}%",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 11.sp,
                                            color = if (zoomScale > 1.05f) Color(0xFF0284C7) else (if (isNightMode) Color.White else Color(0xFF0F172A)),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }

                                    // Zoom In [+]
                                    IconButton(
                                        onClick = {
                                            zoomScale = (zoomScale + 0.25f).coerceAtMost(2.5f)
                                        },
                                        enabled = zoomScale < 2.5f,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "Zoom In",
                                            tint = if (zoomScale < 2.5f) (if (isNightMode) Color.White else Color(0xFF0F172A)) else Color.Gray.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp)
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

    // Jump to Page Dialog
    if (showJumpDialog) {
        var inputPage by remember { mutableStateOf(currentVisiblePage.toString()) }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Jump to Page", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter page number (1 to $totalPages):", fontSize = 12.sp)
                    OutlinedTextField(
                        value = inputPage,
                        onValueChange = { inputPage = it.filter { c -> c.isDigit() } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val p = inputPage.toIntOrNull()
                        if (p != null && p in 1..totalPages) {
                            coroutineScope.launch {
                                listState.animateScrollToItem(p - 1)
                            }
                        }
                        showJumpDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("Go")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun PdfPageItem(
    pageIndex: Int,
    engine: PdfRenderEngine,
    renderWidthPx: Int,
    pageWidthDp: Dp,
    isNightMode: Boolean,
    onDoubleTap: () -> Unit
) {
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(true) }

    LaunchedEffect(pageIndex, renderWidthPx) {
        isRendering = true
        val bmp = engine.renderPage(pageIndex, renderWidthPx)
        pageBitmap = bmp
        isRendering = false
    }

    Card(
        modifier = Modifier
            .width(pageWidthDp)
            .wrapContentHeight()
            .pointerInput(pageIndex) {
                detectTapGestures(
                    onDoubleTap = { onDoubleTap() }
                )
            },
        shape = RoundedCornerShape(6.dp),
        colors = CardDefaults.cardColors(containerColor = if (isNightMode) Color(0xFF1E293B) else Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val bmp = pageBitmap
            if (bmp != null) {
                val colorFilter = if (isNightMode) {
                    // Invert colors for Night Mode
                    ColorFilter.colorMatrix(
                        ColorMatrix(
                            floatArrayOf(
                                -1f, 0f, 0f, 0f, 255f,
                                0f, -1f, 0f, 0f, 255f,
                                0f, 0f, -1f, 0f, 255f,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                } else null

                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Page ${pageIndex + 1}",
                    contentScale = ContentScale.FillWidth,
                    colorFilter = colorFilter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                )
            } else {
                // Stable A4 Aspect-Ratio placeholder while page is rendering
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f / 1.414f)
                        .background(if (isNightMode) Color(0xFF1E293B) else Color(0xFFF8FAFC)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF0284C7)
                        )
                        Text(
                            text = "Rendering Page ${pageIndex + 1}...",
                            fontSize = 11.sp,
                            color = if (isNightMode) Color(0xFF94A3B8) else Color(0xFF64748B)
                        )
                    }
                }
            }

            // Bottom Page Label Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = if (isNightMode) Color(0xFF0F172A) else Color(0xFFF1F5F9)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Page ${pageIndex + 1}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isNightMode) Color(0xFF94A3B8) else Color(0xFF64748B)
                    )
                    Text(
                        text = "Double-tap to zoom",
                        fontSize = 9.sp,
                        color = if (isNightMode) Color(0xFF64748B) else Color(0xFF94A3B8)
                    )
                }
            }
        }
    }
}
