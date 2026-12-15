package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.viewinterop.AndroidView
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
 * Checks if a given media URL is a video stream or clip (MP4, WebM, MOV, Cloudinary Video).
 */
fun isVideoMediaUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val clean = url.trim().lowercase(java.util.Locale.ROOT)
    return clean.endsWith(".mp4") ||
            clean.endsWith(".webm") ||
            clean.endsWith(".mkv") ||
            clean.endsWith(".mov") ||
            clean.endsWith(".3gp") ||
            clean.contains(".mp4?") ||
            clean.contains(".webm?") ||
            clean.contains(".mkv?") ||
            clean.contains(".mov?") ||
            clean.contains(".3gp?") ||
            clean.contains("/video/upload/") ||
            clean.contains("/video/") ||
            clean.contains("resource_type=video") ||
            clean.contains("content_type=video") ||
            clean.contains("video_url")
}

/**
 * Checks if a given media URL is an animated GIF.
 */
fun isGifMediaUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val clean = url.trim().lowercase(java.util.Locale.ROOT)
    return clean.endsWith(".gif") ||
            clean.contains(".gif?") ||
            clean.contains("format=gif")
}

/**
 * Returns the instant thumbnail / poster image URL for any video.
 * For Cloudinary video uploads: replacing video extension with .jpg fetches the CDN poster frame in <50ms.
 */
fun getVideoPosterUrl(url: String): String {
    val clean = url.trim()
    if (clean.contains("/video/upload/")) {
        return clean
            .replace(".mp4", ".jpg")
            .replace(".webm", ".jpg")
            .replace(".mov", ".jpg")
            .replace(".mkv", ".jpg")
            .replace(".3gp", ".jpg")
    }
    return clean
}

/**
 * Universal Question Media Component:
 * - Seamlessly loads Cloudinary CDN URLs, any HTTP/HTTPS URLs, and Base64 Data URIs.
 * - Native Animated GIF looping via Coil + ImageDecoderDecoder.
 * - Rock-solid 3D Video Clip playback with guaranteed non-zero bounds, instant poster display, and inline/fullscreen player.
 * - Built-in Tap-to-Zoom with full Pinch-to-Zoom & Pan support.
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

    val isVideo = isVideoMediaUrl(cleanUrl)
    val isGif = isGifMediaUrl(cleanUrl)
    val posterUrl = if (isVideo) getVideoPosterUrl(cleanUrl) else cleanUrl

    // Inline playback state for video cards
    var isPlayingInline by remember { mutableStateOf(false) }

    // Check if it's a Base64 data URI or raw Base64
    val isBase64 = cleanUrl.startsWith("data:image", ignoreCase = true) ||
            (!cleanUrl.startsWith("http://", ignoreCase = true) &&
                !cleanUrl.startsWith("https://", ignoreCase = true) &&
                !cleanUrl.startsWith("file://", ignoreCase = true) &&
                cleanUrl.length > 200)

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
                        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
                        var sampleSize = 1
                        val maxDim = 1280
                        while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
                            sampleSize *= 2
                        }
                        val decodeOpts = BitmapFactory.Options().apply {
                            inSampleSize = sampleSize
                            inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                        }
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                            ?: BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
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
        color = Color(0xFF0F172A),
        border = BorderStroke(1.dp, Color(0xFF334155)),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (isVideo) 180.dp else minHeight, max = if (isVideo) 260.dp else maxHeight),
            contentAlignment = Alignment.Center
        ) {
            when {
                isVideo -> {
                    // Video Card: Poster image is ALWAYS visible as background, with Play overlay or inline VideoView
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        // Poster image layer (always loads first so screen is never blank)
                        if (posterUrl != cleanUrl || !isVideoMediaUrl(posterUrl)) {
                            AsyncImage(
                                model = posterUrl,
                                contentDescription = "Video Poster",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF1E293B)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Solution Video Clip",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        if (isPlayingInline) {
                            // Active inline player
                            VideoClipPlayer(
                                videoUrl = cleanUrl,
                                posterUrl = posterUrl,
                                modifier = Modifier.fillMaxSize(),
                                isMuted = true,
                                autoPlay = true,
                                onFullscreenClick = { showZoomModal = true }
                            )
                        } else {
                            // Darkened overlay with prominent Play Button
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .clickable { isPlayingInline = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0284C7).copy(alpha = 0.9f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play Video",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }

                        // Top-left Video Badge
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.75f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "3D Clip / Video",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8)
                            )
                        }

                        // Bottom-right Fullscreen / Zoom button
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.75f))
                                .clickable { showZoomModal = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Fullscreen,
                                    contentDescription = "Fullscreen Player",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Full Player",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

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
                        Text("Loading image...", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    }
                }

                decodedBitmap != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = enableZoomOnTap) { showZoomModal = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = decodedBitmap!!.asImageBitmap(),
                            contentDescription = contentDescription,
                            contentScale = contentScale,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minHeight, max = maxHeight)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                }

                else -> {
                    // Standard Cloudinary CDN / HTTP URL / Animated GIF
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = enableZoomOnTap) { showZoomModal = true },
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = cleanUrl,
                            contentDescription = contentDescription,
                            contentScale = contentScale,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minHeight, max = maxHeight)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )

                        // Bottom-right Zoom / GIF Badge
                        if (enableZoomOnTap) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.7f))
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
                                        text = if (isGif) "GIF • Zoom" else "Zoom",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-Screen Pinch-to-Zoom / Full Video Modal Dialog
    if (showZoomModal) {
        PinchToZoomImageDialog(
            imageUrl = cleanUrl,
            posterUrl = posterUrl,
            decodedBitmap = decodedBitmap,
            onDismiss = { showZoomModal = false }
        )
    }
}

/**
 * Interactive Pinch-to-Zoom Dialog:
 * - 2-finger pinch scaling (up to 5x) and drag-panning for images and animated GIFs.
 * - Full interactive video player with controls (Play, Pause, Mute, Fullscreen, Replay) for 3D reasoning clips.
 */
@Composable
fun PinchToZoomImageDialog(
    imageUrl: String,
    posterUrl: String = imageUrl,
    decodedBitmap: Bitmap? = null,
    onDismiss: () -> Unit
) {
    val isVideo = isVideoMediaUrl(imageUrl)
    val isGif = isGifMediaUrl(imageUrl)

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
        ) {
            if (isVideo) {
                // Interactive Video Player for 3D reasoning clips
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    VideoClipPlayer(
                        videoUrl = imageUrl,
                        posterUrl = posterUrl,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        isMuted = false,
                        autoPlay = true,
                        showControls = true
                    )
                }
            } else {
                // Interactive Pinch & Pan Container for Diagrams, Images, and Animated GIFs
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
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
                // Mode indicator
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = when {
                            isVideo -> "3D Clip Player"
                            isGif -> "Animated GIF • ${(scale * 100).toInt()}%"
                            else -> "Zoom: ${(scale * 100).toInt()}% • Pinch to zoom"
                        },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (scale > 1.1f && !isVideo) {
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
                            .background(Color.White.copy(alpha = 0.25f))
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }
        }
    }
}

/**
 * Robust Video Clip Player backed by Android TextureView & MediaPlayer.
 * - Explicit layout height ensures TextureView is always measured with non-zero dimensions.
 * - Backdrop poster image guarantees 0ms display time (no black screen while buffering).
 * - Full controls: Play/Pause, Mute/Unmute, Replay, Fullscreen.
 */
@Composable
fun VideoClipPlayer(
    videoUrl: String,
    posterUrl: String = videoUrl,
    modifier: Modifier = Modifier,
    isMuted: Boolean = true,
    autoPlay: Boolean = true,
    showControls: Boolean = true,
    onFullscreenClick: (() -> Unit)? = null
) {
    var isBuffering by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(autoPlay) }
    var isMuteState by remember { mutableStateOf(isMuted) }
    var mediaPlayerRef by remember { mutableStateOf<android.media.MediaPlayer?>(null) }

    DisposableEffect(videoUrl) {
        onDispose {
            try {
                mediaPlayerRef?.stop()
                mediaPlayerRef?.release()
            } catch (_: Exception) {}
            mediaPlayerRef = null
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // Fallback / Backdrop poster image so user never sees a black screen
        AsyncImage(
            model = posterUrl,
            contentDescription = "Video Poster",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        // Native TextureView rendering MediaPlayer frames
        AndroidView(
            factory = { ctx ->
                android.view.TextureView(ctx).apply {
                    surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                            try {
                                val surface = android.view.Surface(st)
                                val mp = android.media.MediaPlayer().apply {
                                    setSurface(surface)
                                    val attributes = android.media.AudioAttributes.Builder()
                                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
                                        .build()
                                    setAudioAttributes(attributes)
                                    setDataSource(ctx, Uri.parse(videoUrl))
                                    isLooping = true
                                    val vol = if (isMuteState) 0f else 1f
                                    setVolume(vol, vol)
                                    setOnPreparedListener { prepared ->
                                        isBuffering = false
                                        hasError = false
                                        if (isPlaying) {
                                            prepared.start()
                                        }
                                    }
                                    setOnInfoListener { _, what, _ ->
                                        if (what == android.media.MediaPlayer.MEDIA_INFO_BUFFERING_START) isBuffering = true
                                        if (what == android.media.MediaPlayer.MEDIA_INFO_BUFFERING_END) isBuffering = false
                                        true
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        hasError = true
                                        isBuffering = false
                                        true
                                    }
                                    prepareAsync()
                                }
                                mediaPlayerRef = mp
                            } catch (_: Exception) {
                                hasError = true
                                isBuffering = false
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {}
                        override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                            try {
                                mediaPlayerRef?.stop()
                                mediaPlayerRef?.release()
                            } catch (_: Exception) {}
                            mediaPlayerRef = null
                            return true
                        }
                        override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {
                            isBuffering = false
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Buffering Indicator
        if (isBuffering && !hasError) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 2.5.dp,
                    color = Color(0xFF38BDF8)
                )
            }
        }

        // Error message overlay
        if (hasError) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(24.dp)
                )
                Text("Video stream unavailable", color = Color.White, fontSize = 11.sp)
                IconButton(
                    onClick = {
                        hasError = false
                        isBuffering = true
                        try {
                            mediaPlayerRef?.prepareAsync()
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Retry", tint = Color.White)
                }
            }
        }

        // Tap to toggle play/pause overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable {
                    mediaPlayerRef?.let { mp ->
                        try {
                            if (mp.isPlaying) {
                                mp.pause()
                                isPlaying = false
                            } else {
                                mp.start()
                                isPlaying = true
                            }
                        } catch (_: Exception) {}
                    }
                }
        )

        // Centered Big Play Button when paused
        if (!isPlaying && !isBuffering && !hasError) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        // Bottom Controls Bar
        if (showControls) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Play/Pause button
                    IconButton(
                        onClick = {
                            mediaPlayerRef?.let { mp ->
                                try {
                                    if (mp.isPlaying) {
                                        mp.pause()
                                        isPlaying = false
                                    } else {
                                        mp.start()
                                        isPlaying = true
                                    }
                                } catch (_: Exception) {}
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Mute / Unmute button
                    IconButton(
                        onClick = {
                            val newMute = !isMuteState
                            isMuteState = newMute
                            mediaPlayerRef?.let { mp ->
                                try {
                                    val vol = if (newMute) 0f else 1f
                                    mp.setVolume(vol, vol)
                                } catch (_: Exception) {}
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isMuteState) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = if (isMuteState) "Unmute" else "Mute",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Replay button
                    IconButton(
                        onClick = {
                            mediaPlayerRef?.let { mp ->
                                try {
                                    mp.seekTo(0)
                                    mp.start()
                                    isPlaying = true
                                } catch (_: Exception) {}
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Replay",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (onFullscreenClick != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = onFullscreenClick,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fullscreen,
                                contentDescription = "Fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
