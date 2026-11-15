package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Global In-Memory Cache for Base64 Decoded Bitmaps.
 * Prevents repeated CPU decoding on UI recomposition and scrolling.
 */
object QuestionImageCache {
    private val maxMemory = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSize = maxMemory / 8 // 1/8th of available memory for cache
    private val memoryCache = object : LruCache<String, Bitmap>(cacheSize) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return bitmap.byteCount / 1024
        }
    }

    fun get(key: String): Bitmap? = synchronized(this) { memoryCache.get(key) }
    fun put(key: String, bitmap: Bitmap) = synchronized(this) { memoryCache.put(key, bitmap) }
}

/**
 * Universal Question Image Component:
 * - Seamlessly loads Cloudinary CDN URLs, any HTTP/HTTPS URLs, and Base64 Data URIs.
 * - Built-in Tap-to-Zoom with full Pinch-to-Zoom & Pan support.
 * - Clean loading spinner and error fallbacks.
 */
@Composable
fun UniversalQuestionImage(
    imageUrl: String?,
    contentDescription: String? = "Question Image",
    modifier: Modifier = Modifier,
    minHeight: Dp = 120.dp,
    maxHeight: Dp = 260.dp,
    contentScale: ContentScale = ContentScale.Fit,
    enableZoomOnTap: Boolean = true,
    shape: RoundedCornerShape = RoundedCornerShape(10.dp)
) {
    if (imageUrl.isNullOrBlank()) return

    val cleanUrl = imageUrl.trim()
    var showZoomModal by remember { mutableStateOf(false) }

    // Check if it's a Base64 data URI or raw Base64
    val isBase64 = cleanUrl.startsWith("data:image", ignoreCase = true) ||
            (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true) && cleanUrl.length > 200)

    var decodedBitmap by remember(cleanUrl) {
        mutableStateOf<Bitmap?>(if (isBase64) QuestionImageCache.get(cleanUrl) else null)
    }
    var isDecodingBase64 by remember(cleanUrl) { mutableStateOf(isBase64 && decodedBitmap == null) }

    LaunchedEffect(cleanUrl) {
        if (isBase64 && decodedBitmap == null) {
            isDecodingBase64 = true
            withContext(Dispatchers.IO) {
                try {
                    val base64Data = if (cleanUrl.contains(",")) {
                        cleanUrl.substringAfter(",")
                    } else {
                        cleanUrl
                    }
                    val bytes = Base64.decode(base64Data, Base64.DEFAULT)
                    if (bytes != null && bytes.isNotEmpty()) {
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bmp != null) {
                            QuestionImageCache.put(cleanUrl, bmp)
                            decodedBitmap = bmp
                        }
                    }
                } catch (_: Exception) {}
            }
            isDecodingBase64 = false
        }
    }

    Surface(
        shape = shape,
        color = Color(0xFFF8FAFC),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enableZoomOnTap) { showZoomModal = true }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight, max = maxHeight)
                .padding(6.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                isDecodingBase64 -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF0284C7)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Loading image...", fontSize = 11.sp, color = Color(0xFF64748B))
                    }
                }
                decodedBitmap != null -> {
                    Image(
                        bitmap = decodedBitmap!!.asImageBitmap(),
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = minHeight, max = maxHeight)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
                else -> {
                    // Standard Cloudinary CDN / HTTP URL
                    AsyncImage(
                        model = cleanUrl,
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = minHeight, max = maxHeight)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
            }

            // Tap to zoom hint badge in bottom-right corner
            if (enableZoomOnTap) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = "Tap to zoom",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Zoom",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    // Full-Screen Pinch-to-Zoom Modal Dialog
    if (showZoomModal) {
        PinchToZoomImageDialog(
            imageUrl = cleanUrl,
            decodedBitmap = decodedBitmap,
            onDismiss = { showZoomModal = false }
        )
    }
}

/**
 * Interactive Pinch-to-Zoom Dialog with 2-finger pinch scaling (up to 5x) and drag-panning.
 */
@Composable
fun PinchToZoomImageDialog(
    imageUrl: String,
    decodedBitmap: Bitmap? = null,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
        ) {
            // Interactive Pinch & Pan Container
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                // Double tap resets or toggles 2x zoom
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.2f
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(0.8f, 5.0f)
                            if (scale > 1f) {
                                val maxX = (size.width * (scale - 1f)) / 2f
                                val maxY = (size.height * (scale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            } else {
                                offset = Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (decodedBitmap != null) {
                    Image(
                        bitmap = decodedBitmap.asImageBitmap(),
                        contentDescription = "Zoomed Image",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }
                    )
                } else {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = "Zoomed Image",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }
                    )
                }
            }

            // Top Bar Controls (Close & Reset Zoom)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Scale indicator
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Zoom: ${(scale * 100).toInt()}% • Pinch to zoom",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (scale > 1.1f) {
                        IconButton(
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f))
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reset Zoom", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }
        }
    }
}
