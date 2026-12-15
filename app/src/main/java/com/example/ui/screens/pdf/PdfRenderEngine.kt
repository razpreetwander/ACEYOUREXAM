package com.example.ui.screens.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class PdfRenderEngine(
    private val context: Context,
    private val pdfUrl: String
) {
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    var pageCount: Int = 0
        private set

    // Memory LRU Cache for rendered page bitmaps (max 16 pages in memory)
    private val pageBitmapCache = object : LruCache<Int, Bitmap>(16) {
        override fun entryRemoved(evicted: Boolean, key: Int?, oldValue: Bitmap?, newValue: Bitmap?) {
            // Keep memory managed
        }
    }

    suspend fun loadAndInit(): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val localFile = getOrDownloadPdfFile()
            if (!localFile.exists() || localFile.length() <= 0) {
                return@withContext Result.failure(Exception("PDF file could not be downloaded or is empty"))
            }

            val pfd = ParcelFileDescriptor.open(localFile, ParcelFileDescriptor.MODE_READ_ONLY)
            fileDescriptor = pfd
            val renderer = PdfRenderer(pfd)
            pdfRenderer = renderer
            pageCount = renderer.pageCount
            Result.success(pageCount)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getLocalPdfFile(): File? = withContext(Dispatchers.IO) {
        runCatching { getOrDownloadPdfFile() }.getOrNull()
    }

    private suspend fun getOrDownloadPdfFile(): File = withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, "pdf_cache").apply { if (!exists()) mkdirs() }
        val hash = hashUrl(pdfUrl)
        val targetFile = File(cacheDir, "$hash.pdf")

        // If cached file already exists with non-trivial size (>10KB), reuse it
        if (targetFile.exists() && targetFile.length() > 1024) {
            return@withContext targetFile
        }

        // Copy bundled offline PDF asset directly into cache
        val assetPath = when {
            pdfUrl.startsWith("file:///android_asset/") ->
                pdfUrl.removePrefix("file:///android_asset/").trimStart('/')
            pdfUrl.startsWith("asset://") ->
                pdfUrl.removePrefix("asset://").trimStart('/')
            else -> null
        }
        if (assetPath != null) {
            val tempFile = File(cacheDir, "$hash.tmp")
            context.assets.open(assetPath).use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (tempFile.exists() && tempFile.length() > 0) {
                if (targetFile.exists()) targetFile.delete()
                tempFile.renameTo(targetFile)
            }
            return@withContext targetFile
        }

        // Download from URL
        val url = URL(pdfUrl)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 30000
            readTimeout = 45000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "AceYourExam-App/1.0")
        }

        val code = conn.responseCode
        if (code !in 200..299) {
            val errorText = try {
                conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            } catch (_: Exception) { "" }

            if (code == 401 && errorText.contains("ACL failure", ignoreCase = true)) {
                throw Exception("Document Cloud Storage access restricted or delivery disabled on host server (401 ACL).")
            } else {
                throw Exception("Failed to load document from Cloud Storage (HTTP $code)")
            }
        }

        val tempFile = File(cacheDir, "$hash.tmp")
        conn.inputStream.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }

        if (tempFile.exists() && tempFile.length() > 0) {
            if (targetFile.exists()) targetFile.delete()
            tempFile.renameTo(targetFile)
        }
        targetFile
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int = 1080): Bitmap? = withContext(Dispatchers.Default) {
        val cached = pageBitmapCache.get(pageIndex)
        if (cached != null && !cached.isRecycled) {
            return@withContext cached
        }

        val renderer = pdfRenderer ?: return@withContext null
        if (pageIndex < 0 || pageIndex >= pageCount) return@withContext null

        synchronized(renderer) {
            try {
                val page = renderer.openPage(pageIndex)
                val aspect = page.height.toFloat() / page.width.toFloat()
                val width = targetWidthPx.coerceIn(720, 2400)
                val height = (width * aspect).toInt().coerceAtLeast(300)

                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(android.graphics.Color.WHITE)

                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()

                pageBitmapCache.put(pageIndex, bitmap)
                bitmap
            } catch (_: Exception) {
                null
            }
        }
    }

    fun close() {
        try {
            pageBitmapCache.evictAll()
            pdfRenderer?.close()
            fileDescriptor?.close()
        } catch (_: Exception) {}
        pdfRenderer = null
        fileDescriptor = null
    }

    private fun hashUrl(url: String): String {
        return try {
            val md = MessageDigest.getInstance("MD5")
            val bytes = md.digest(url.toByteArray())
            bytes.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            url.hashCode().toString()
        }
    }
}
