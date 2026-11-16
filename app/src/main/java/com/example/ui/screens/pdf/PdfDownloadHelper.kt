package com.example.ui.screens.pdf

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast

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
            val fileName = if (safeName.endsWith(".pdf", ignoreCase = true)) safeName else "$safeName.pdf"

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
                Toast.makeText(context, "✓ Download started! Check notification tray.", Toast.LENGTH_LONG).show()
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
}
