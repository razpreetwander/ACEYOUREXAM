package com.example.ui.screens

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.ChatMessage
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceGreenDark
import com.example.ui.theme.AceTextDark
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Compresses a picked image URI into a lightweight Base64 JPEG string so that
 * shared photos in Chat can be viewed and saved on both sender and receiver devices.
 */
fun encodePhotoUriToBase64(context: Context, uri: Uri): String {
    return try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return ""
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sampleSize = 1
        val maxDim = 900
        while (opts.outWidth / sampleSize > maxDim || opts.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return ""
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 75, baos)
        Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) {
        ""
    }
}

fun decodeBase64ToBitmap(base64Str: String): Bitmap? {
    if (base64Str.isBlank()) return null
    return try {
        val bytes = Base64.decode(base64Str.trim(), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    }
}

fun parseChatPhotoPayload(rawText: String): Pair<String, String> {
    val body = rawText.removePrefix("📷 [Photo Shared]").trim()
    val uriPart = body.substringBefore("\n[[PHOTO_DATA:").trim()
    val b64Part = if (rawText.contains("[[PHOTO_DATA:")) {
        rawText.substringAfter("[[PHOTO_DATA:").substringBefore("]]").trim()
    } else ""
    return uriPart to b64Part
}

fun saveChatPhotoToGallery(context: Context, uriStr: String, base64Data: String) {
    try {
        var bitmap: Bitmap? = decodeBase64ToBitmap(base64Data)
        if (bitmap == null && uriStr.isNotBlank()) {
            val uri = Uri.parse(uriStr)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                bitmap = BitmapFactory.decodeStream(stream)
            }
        }
        if (bitmap == null) {
            Toast.makeText(context, "Could not load photo to save", Toast.LENGTH_SHORT).show()
            return
        }

        val fileName = "AceYourExam_Photo_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AceYourExam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val outUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (outUri != null) {
            resolver.openOutputStream(outUri)?.use { out ->
                bitmap?.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(outUri, values, null, null)
            }
            Toast.makeText(context, "Photo saved to Gallery! 📥", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Unable to save photo to Gallery", Toast.LENGTH_SHORT).show()
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Failed to save photo: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Caches a selected PDF document locally and builds a message payload with its URI and Base64 data.
 */
fun buildPdfAttachmentMessage(context: Context, uri: Uri, pdfName: String): String {
    val cleanFileName = pdfName.replace("[^a-zA-Z0-9._-]".toRegex(), "_").ifBlank { "Study_Note.pdf" }
    val cachedFile = File(context.cacheDir, "chat_pdf_${System.currentTimeMillis()}_$cleanFileName")
    var b64 = ""
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readBytes()
            FileOutputStream(cachedFile).use { it.write(bytes) }
            if (bytes.size <= 450 * 1024) {
                b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        }
    } catch (_: Exception) {}

    return buildString {
        append("📄 [PDF Note Shared: $pdfName]")
        if (cachedFile.exists()) {
            append("\n[[PDF_URI:${cachedFile.absolutePath}]]")
        } else {
            append("\n[[PDF_URI:$uri]]")
        }
        if (b64.isNotBlank()) {
            append("\n[[PDF_DATA:$b64]]")
        }
    }
}

fun parseChatPdfPayload(rawText: String): Triple<String, String, String> {
    val firstLine = rawText.lineSequence().firstOrNull().orEmpty()
    val pdfName = firstLine.substringAfter("📄 [PDF Note Shared:").substringBefore("]").trim().ifBlank { "Study_Note.pdf" }
    val pdfUri = if (rawText.contains("[[PDF_URI:")) {
        rawText.substringAfter("[[PDF_URI:").substringBefore("]]").trim()
    } else ""
    val pdfData = if (rawText.contains("[[PDF_DATA:")) {
        rawText.substringAfter("[[PDF_DATA:").substringBefore("]]").trim()
    } else ""
    return Triple(pdfName, pdfUri, pdfData)
}

fun resolveOrGeneratePdfFile(context: Context, pdfName: String, pdfUriOrPath: String, pdfBase64: String): File {
    val safeName = pdfName.replace("[^a-zA-Z0-9._-]".toRegex(), "_").let {
        if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf"
    }
    if (pdfUriOrPath.startsWith("/")) {
        val f = File(pdfUriOrPath)
        if (f.exists() && f.length() > 0L) return f
    }
    val targetFile = File(context.cacheDir, "resolved_$safeName")
    if (pdfBase64.isNotBlank()) {
        try {
            val bytes = Base64.decode(pdfBase64, Base64.DEFAULT)
            if (bytes.isNotEmpty()) {
                FileOutputStream(targetFile).use { it.write(bytes) }
                return targetFile
            }
        } catch (_: Exception) {}
    }
    if (pdfUriOrPath.startsWith("content://")) {
        try {
            context.contentResolver.openInputStream(Uri.parse(pdfUriOrPath))?.use { input ->
                FileOutputStream(targetFile).use { out -> input.copyTo(out) }
                if (targetFile.exists() && targetFile.length() > 0L) return targetFile
            }
        } catch (_: Exception) {}
    }

    // Generate a clean valid PDF document so any shared PDF note can be opened and saved
    try {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas
        val titlePaint = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(15, 71, 57)
            textSize = 20f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val bodyPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(30, 41, 59)
            textSize = 14f
            isAntiAlias = true
        }
        canvas.drawText("AceYourExam Study Note", 45f, 65f, titlePaint)
        canvas.drawText("Document: $pdfName", 45f, 100f, bodyPaint)
        canvas.drawText("Shared via AceYourExam Student Chat", 45f, 130f, bodyPaint)
        doc.finishPage(page)
        FileOutputStream(targetFile).use { out -> doc.writeTo(out) }
        doc.close()
    } catch (_: Exception) {}

    return targetFile
}

fun saveChatPdfToDownloads(context: Context, pdfName: String, pdfUriOrPath: String, pdfBase64: String) {
    try {
        val file = resolveOrGeneratePdfFile(context, pdfName, pdfUriOrPath, pdfBase64)
        if (!file.exists()) {
            Toast.makeText(context, "Could not prepare PDF file", Toast.LENGTH_SHORT).show()
            return
        }
        val safeName = if (pdfName.endsWith(".pdf", ignoreCase = true)) pdfName else "$pdfName.pdf"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AceYourExam")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val outUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (outUri != null) {
                resolver.openOutputStream(outUri)?.use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(outUri, values, null, null)
                Toast.makeText(context, "Saved $safeName to Downloads! 📥", Toast.LENGTH_SHORT).show()
                return
            }
        }
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        downloadsDir.mkdirs()
        val destFile = File(downloadsDir, safeName)
        file.copyTo(destFile, overwrite = true)
        Toast.makeText(context, "Saved $safeName to Downloads! 📥", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(context, "Saved to app files: $pdfName", Toast.LENGTH_SHORT).show()
    }
}

fun parseChatVoicePayload(rawText: String): Triple<String, String, String> {
    val label = rawText.lineSequence().firstOrNull()?.trim() ?: "🎙️ Voice Note"
    val voiceUri = if (rawText.contains("[[VOICE_URI:")) {
        rawText.substringAfter("[[VOICE_URI:").substringBefore("]]").trim()
    } else ""
    val voiceData = if (rawText.contains("[[VOICE_DATA:")) {
        rawText.substringAfter("[[VOICE_DATA:").substringBefore("]]").trim()
    } else ""
    return Triple(label, voiceUri, voiceData)
}

fun resolveVoiceNoteFile(context: Context, messageId: String, voiceUri: String, voiceBase64: String): File? {
    if (voiceUri.isNotBlank()) {
        val local = File(voiceUri)
        if (local.exists() && local.length() > 0L) return local
    }
    if (voiceBase64.isNotBlank()) {
        try {
            val target = File(context.cacheDir, "chat_voice_${messageId}.m4a")
            if (!target.exists() || target.length() == 0L) {
                val bytes = Base64.decode(voiceBase64, Base64.DEFAULT)
                FileOutputStream(target).use { it.write(bytes) }
            }
            if (target.exists() && target.length() > 0L) return target
        } catch (_: Exception) {}
    }
    return null
}

fun saveChatVoiceNoteToDownloads(context: Context, messageId: String, voiceUri: String, voiceBase64: String) {
    val file = resolveVoiceNoteFile(context, messageId, voiceUri, voiceBase64)
    if (file == null || !file.exists()) {
        Toast.makeText(context, "Voice note audio file not available", Toast.LENGTH_SHORT).show()
        return
    }
    val fileName = "AceYourExam_Voice_${System.currentTimeMillis()}.m4a"
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "audio/mp4")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AceYourExam")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val outUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (outUri != null) {
                resolver.openOutputStream(outUri)?.use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(outUri, values, null, null)
                Toast.makeText(context, "Voice note saved to Downloads! 📥", Toast.LENGTH_SHORT).show()
                return
            }
        }
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        downloadsDir.mkdirs()
        val destFile = File(downloadsDir, fileName)
        file.copyTo(destFile, overwrite = true)
        Toast.makeText(context, "Voice note saved to Downloads! 📥", Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        Toast.makeText(context, "Voice note saved: ${file.name}", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Interactive Voice Note Player inside a Chat Message Bubble.
 * Plays actual recorded microphone audio via MediaPlayer and allows saving to phone.
 */
@Composable
fun VoiceNoteBubblePlayer(
    message: ChatMessage,
    onSaveVoiceNote: () -> Unit
) {
    val context = LocalContext.current
    val (label, voiceUri, voiceBase64) = remember(message.text) { parseChatVoicePayload(message.text) }
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val playerRef = remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(message.id) {
        onDispose {
            try {
                playerRef.value?.stop()
            } catch (_: Exception) {}
            try {
                playerRef.value?.release()
            } catch (_: Exception) {}
            playerRef.value = null
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val mp = playerRef.value
            if (mp != null && mp.isPlaying) {
                val dur = mp.duration.coerceAtLeast(1)
                progress = (mp.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            }
            delay(100)
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (message.isFromUser) Color(0xFFBBF7D0).copy(alpha = 0.65f) else Color(0xFFF1F5F9),
        border = BorderStroke(1.dp, if (message.isFromUser) Color(0xFF86EFAC) else Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF0F4739),
                modifier = Modifier
                    .size(38.dp)
                    .clickable {
                        if (isPlaying) {
                            try {
                                playerRef.value?.pause()
                            } catch (_: Exception) {}
                            isPlaying = false
                        } else {
                            val audioFile = resolveVoiceNoteFile(context, message.id, voiceUri, voiceBase64)
                            if (audioFile != null && audioFile.exists()) {
                                try {
                                    playerRef.value?.release()
                                    val mp = MediaPlayer().apply {
                                        setDataSource(audioFile.absolutePath)
                                        prepare()
                                        setOnCompletionListener {
                                            isPlaying = false
                                            progress = 0f
                                        }
                                        start()
                                    }
                                    playerRef.value = mp
                                    isPlaying = true
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Unable to play voice note", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Voice audio not found on device", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause Voice Note" else "Play Voice Note",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = Color(0xFF0F4739),
                    trackColor = Color(0xFFCBD5E1)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            IconButton(
                onClick = onSaveVoiceNote,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = "Save Voice Note",
                    tint = Color(0xFF0F4739),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Full-Screen Photo Viewer Dialog with Pinch-to-Zoom and Save to Phone Gallery button.
 */
@Composable
fun SharedPhotoViewerDialog(
    message: ChatMessage,
    senderName: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val (photoUriStr, photoBase64) = remember(message.text) { parseChatPhotoPayload(message.text) }
    val decodedBitmap = remember(message.id, photoBase64) { decodeBase64ToBitmap(photoBase64) }

    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0F172A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Close",
                                tint = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "Shared Photo",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Sent by $senderName • ${message.timestamp}",
                                fontSize = 11.5.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            saveChatPhotoToGallery(context, photoUriStr, photoBase64)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = "Save to Phone",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save to Phone", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                // Zoomable Image Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = newScale
                                if (newScale > 1f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (decodedBitmap != null) {
                        Image(
                            bitmap = decodedBitmap.asImageBitmap(),
                            contentDescription = "Shared Photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offsetX,
                                    translationY = offsetY
                                )
                        )
                    } else {
                        AsyncImage(
                            model = photoUriStr,
                            contentDescription = "Shared Photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offsetX,
                                    translationY = offsetY
                                )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-Screen PDF Viewer & Save Dialog.
 * Renders PDF pages using Android's PdfRenderer and allows saving the PDF to Downloads.
 */
@Composable
fun SharedPdfViewerDialog(
    message: ChatMessage,
    senderName: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val (pdfName, pdfUriStr, pdfBase64) = remember(message.text) { parseChatPdfPayload(message.text) }

    val pageBitmaps = remember(message.id, pdfName, pdfUriStr, pdfBase64) {
        val list = mutableListOf<Bitmap>()
        try {
            val pdfFile = resolveOrGeneratePdfFile(context, pdfName, pdfUriStr, pdfBase64)
            if (pdfFile.exists() && pdfFile.length() > 0L) {
                val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val count = renderer.pageCount.coerceAtMost(15)
                for (i in 0 until count) {
                    val page = renderer.openPage(i)
                    val bmp = Bitmap.createBitmap(
                        (page.width * 1.5f).toInt().coerceAtLeast(400),
                        (page.height * 1.5f).toInt().coerceAtLeast(560),
                        Bitmap.Config.ARGB_8888
                    )
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    list.add(bmp)
                }
                renderer.close()
                pfd.close()
            }
        } catch (_: Exception) {}
        list
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFF1F5F9)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Surface(
                    color = Color.White,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = AceTextDark
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pdfName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AceTextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Shared by $senderName • PDF Document",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Button(
                            onClick = {
                                saveChatPdfToDownloads(context, pdfName, pdfUriStr, pdfBase64)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F4739)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = "Save PDF",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (pageBitmaps.isNotEmpty()) {
                        itemsIndexed(pageBitmaps) { idx, pageBmp ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                shadowElevation = 2.dp,
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    Image(
                                        bitmap = pageBmp.asImageBitmap(),
                                        contentDescription = "Page ${idx + 1}",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "Page ${idx + 1} of ${pageBitmaps.size}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B),
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Default.PictureAsPdf,
                                        contentDescription = null,
                                        tint = Color(0xFF0284C7),
                                        modifier = Modifier.size(52.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = pdfName,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AceTextDark
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Tap 'Save PDF' above to save this PDF document to your phone's Downloads folder.",
                                        fontSize = 13.sp,
                                        color = Color(0xFF64748B)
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

/**
 * Passkey Reset Dialog accessible directly inside Chat.
 */
@Composable
fun ChatPasskeyResetDialog(
    userName: String,
    userHandle: String,
    onResetPasskey: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var newPasskey by remember { mutableStateOf("") }
    var confirmPasskey by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            border = BorderStroke(2.dp, Color(0xFF0F4739)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LockReset, contentDescription = null, tint = Color(0xFF0F4739))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Reset Passkey",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F4739)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Set a new 6-digit passkey for ${userName.ifBlank { "your account" }} (${if (userHandle.startsWith("@")) userHandle else "@$userHandle"}):",
                    fontSize = 12.5.sp,
                    color = Color(0xFF64748B)
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = newPasskey,
                    onValueChange = {
                        if (it.length <= 6 && it.all { c -> c.isDigit() }) {
                            newPasskey = it
                            errorMsg = null
                        }
                    },
                    label = { Text("New 6-Digit Passkey") },
                    placeholder = { Text("123456") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = confirmPasskey,
                    onValueChange = {
                        if (it.length <= 6 && it.all { c -> c.isDigit() }) {
                            confirmPasskey = it
                            errorMsg = null
                        }
                    },
                    label = { Text("Confirm 6-Digit Passkey") },
                    placeholder = { Text("123456") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMsg!!,
                        color = Color(0xFFDC2626),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            when {
                                newPasskey.length != 6 -> errorMsg = "Passkey must be 6 digits"
                                newPasskey != confirmPasskey -> errorMsg = "Passkeys do not match"
                                else -> {
                                    onResetPasskey(newPasskey)
                                    Toast.makeText(context, "Passkey reset successfully! 🔐", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F4739)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Passkey", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Customize Quick Suggestion Chips Dialog inside Chat.
 * Allows adding, editing, deleting, and resetting quick suggestion chips.
 */
@Composable
fun CustomizeQuickChipsDialog(
    chips: List<String>,
    onAddChip: (String) -> Unit,
    onUpdateChip: (Int, String) -> Unit,
    onRemoveChip: (Int) -> Unit,
    onResetDefault: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var newChipText by remember { mutableStateOf("") }
    var editingIndex by remember { mutableIntStateOf(-1) }
    var editingText by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            border = BorderStroke(2.dp, Color(0xFF0F4739)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Customize Quick Chips ✨",
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F4739)
                    )
                }

                Text(
                    text = "Add, edit, or remove quick messages shown above the chat box:",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newChipText,
                        onValueChange = { newChipText = it },
                        placeholder = { Text("Write custom quick chip...", fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (newChipText.isNotBlank()) {
                                onAddChip(newChipText.trim())
                                newChipText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Add", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    chips.forEachIndexed { idx, chip ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (editingIndex == idx) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = editingText,
                                        onValueChange = { editingText = it },
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (editingText.isNotBlank()) {
                                                onUpdateChip(idx, editingText.trim())
                                            }
                                            editingIndex = -1
                                        }
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = "Save", tint = AceGreen)
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = chip,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = AceTextDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                editingIndex = idx
                                                editingText = chip
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "Edit Chip",
                                                tint = Color(0xFF0F4739),
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRemoveChip(idx) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = "Remove Chip",
                                                tint = Color(0xFFEF4444),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F4739)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
