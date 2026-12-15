package com.example.ui.screens.pdf

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

object PdfDownloadHelper {

    fun downloadPdfToStorage(
        context: Context,
        pdfUrl: String,
        documentTitle: String
    ): Boolean {
        if (pdfUrl.isBlank()) {
            Toast.makeText(context, "Invalid document URL", Toast.LENGTH_SHORT).show()
            return false
        }

        return try {
            val safeName = documentTitle
                .trim()
                .ifBlank { "Study_Notes_${System.currentTimeMillis()}" }
                .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
                .trim('_')
                .ifBlank { "Study_Notes_${System.currentTimeMillis()}" }
            val fileName = if (safeName.endsWith(".pdf", ignoreCase = true)) safeName else "$safeName.pdf"

            val assetPath = when {
                pdfUrl.startsWith("file:///android_asset/") ->
                    pdfUrl.removePrefix("file:///android_asset/").trimStart('/')
                pdfUrl.startsWith("asset://") ->
                    pdfUrl.removePrefix("asset://").trimStart('/')
                else -> null
            }
            if (assetPath != null) {
                return saveBundledAssetToDownloads(context, assetPath, fileName)
            }

            val request = DownloadManager.Request(Uri.parse(pdfUrl)).apply {
                setTitle(fileName)
                setDescription("Downloading Study Notes PDF...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }

            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            if (manager != null) {
                manager.enqueue(request)
                Toast.makeText(context, "Download started. Check notifications.", Toast.LENGTH_LONG).show()
                true
            } else {
                Toast.makeText(context, "DownloadManager is unavailable on this device", Toast.LENGTH_SHORT).show()
                false
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Download failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            false
        }
    }

    private fun saveBundledAssetToDownloads(
        context: Context,
        assetPath: String,
        fileName: String
    ): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create Downloads entry")
                resolver.openOutputStream(uri)?.use { out ->
                    context.assets.open(assetPath).use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("Could not open Downloads output stream")
            } else {
                @Suppress("DEPRECATION")
                val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetDir = if (publicDir != null && (publicDir.exists() || publicDir.mkdirs()) && publicDir.canWrite()) {
                    publicDir
                } else {
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                }
                val outFile = File(targetDir, fileName)
                context.assets.open(assetPath).use { input ->
                    FileOutputStream(outFile).use { out ->
                        input.copyTo(out)
                    }
                }
            }
            Toast.makeText(context, "Saved PDF to Downloads/$fileName", Toast.LENGTH_LONG).show()
            true
        } catch (e: Exception) {
            Toast.makeText(context, "Save failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            false
        }
    }
}
