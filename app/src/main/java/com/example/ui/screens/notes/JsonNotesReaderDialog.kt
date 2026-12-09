package com.example.ui.screens.notes

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen Compose reader for compact decrypted JSON study notes with instant
 * A4 PDF generation & download export.
 */
@Composable
fun JsonNotesReaderDialog(
    noteId: String,
    noteTitle: String,
    pdfUrl: String = "",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var noteDoc by remember(noteId, pdfUrl) { mutableStateOf<JsonNoteDocument?>(null) }
    var isLoading by remember(noteId) { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }
    var nightMode by remember { mutableStateOf(false) }

    LaunchedEffect(noteId, pdfUrl) {
        isLoading = true
        noteDoc = withContext(Dispatchers.IO) {
            LocalVaultNoteLoader.loadNoteDocument(context, noteId, pdfUrl)
        }
        isLoading = false
    }

    val bgColor = if (nightMode) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    val cardColor = if (nightMode) Color(0xFF1E293B) else Color.White
    val textPrimary = if (nightMode) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val textSecondary = if (nightMode) Color(0xFF94A3B8) else Color(0xFF475569)
    val accentColor = Color(0xFF0F4739)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = bgColor
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Reader Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accentColor)
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = noteDoc?.title ?: noteTitle,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = noteDoc?.let { "${it.examTag} • ${it.estimatedReadMins} min read" } ?: "Smart JSON Notes",
                            color = Color(0xFFA7F3D0),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { nightMode = !nightMode }) {
                        Icon(
                            imageVector = if (nightMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = "Toggle Theme",
                            tint = Color.White
                        )
                    }
                    Button(
                        onClick = {
                            val current = noteDoc ?: return@Button
                            if (isExporting) return@Button
                            isExporting = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    JsonNotePdfExporter.exportToPdf(context, current)
                                }
                                isExporting = false
                                if (res.success && res.shareUri != null) {
                                    Toast.makeText(
                                        context,
                                        "Saved PDF to Downloads/AceYourExam/${res.fileName}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    JsonNotePdfExporter.openOrSharePdf(context, res.shareUri, current.title)
                                } else {
                                    Toast.makeText(
                                        context,
                                        res.errorMessage ?: "Unable to export PDF",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        enabled = noteDoc != null && !isExporting,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Body Content
                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = accentColor)
                        }
                    }
                    noteDoc == null -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.MenuBook,
                                    contentDescription = null,
                                    tint = textSecondary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Study notes content could not be decrypted for ID: $noteId",
                                    color = textSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                    else -> {
                        val doc = noteDoc!!
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (doc.subtitle.isNotBlank()) {
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = cardColor),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = doc.subtitle,
                                            color = textSecondary,
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }

                            itemsIndexed(doc.sections, key = { idx, sec -> "${idx}_${sec.heading}" }) { _, sec ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = cardColor),
                                    shape = RoundedCornerShape(14.dp),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                        Text(
                                            text = sec.heading,
                                            color = if (nightMode) Color(0xFF34D399) else accentColor,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (sec.summary.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(text = sec.summary, color = textSecondary, fontSize = 13.sp)
                                        }
                                        if (sec.bullets.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            sec.bullets.forEach { b ->
                                                Row(modifier = Modifier.padding(vertical = 3.dp)) {
                                                    Text("• ", color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                                                    Text(text = b, color = textPrimary, fontSize = 14.sp, lineHeight = 20.sp)
                                                }
                                            }
                                        }
                                        if (sec.keyPoints.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            sec.keyPoints.forEach { kp ->
                                                Row(
                                                    modifier = Modifier.padding(vertical = 2.dp),
                                                    verticalAlignment = Alignment.Top
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Star,
                                                        contentDescription = null,
                                                        tint = if (nightMode) Color(0xFFFDE68A) else Color(0xFFD97706),
                                                        modifier = Modifier.padding(top = 3.dp).size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = kp,
                                                        color = if (nightMode) Color(0xFFFDE68A) else Color(0xFF92400E),
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 13.5.sp
                                                    )
                                                }
                                            }
                                        }
                                        if (sec.formulasOrTables.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Surface(
                                                color = if (nightMode) Color(0xFF0F172A) else Color(0xFFF1F5F9),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                                    sec.formulasOrTables.forEachIndexed { rIdx, row ->
                                                        if (rIdx > 0) {
                                                            HorizontalDivider(
                                                                modifier = Modifier.padding(vertical = 6.dp),
                                                                color = textSecondary.copy(alpha = 0.2f)
                                                            )
                                                        }
                                                        Text(
                                                            text = row.label,
                                                            color = if (nightMode) Color(0xFF38BDF8) else Color(0xFF0369A1),
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = row.value,
                                                            color = textPrimary,
                                                            fontSize = 13.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (sec.tip.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Surface(
                                                color = if (nightMode) Color(0xFF422006) else Color(0xFFFEF3C7),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                    verticalAlignment = Alignment.Top
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Lightbulb,
                                                        contentDescription = null,
                                                        tint = if (nightMode) Color(0xFFFDE68A) else Color(0xFFD97706),
                                                        modifier = Modifier.padding(top = 2.dp).size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "Exam Tip: ${sec.tip}",
                                                        color = if (nightMode) Color(0xFFFDE68A) else Color(0xFF78350F),
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (doc.quickRevisionOneLiners.isNotEmpty()) {
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (nightMode) Color(0xFF064E3B) else Color(0xFFECFDF5)
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.Bolt,
                                                    contentDescription = null,
                                                    tint = if (nightMode) Color(0xFF6EE7B7) else Color(0xFF065F46),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Quick Revision One-Liners",
                                                    color = if (nightMode) Color(0xFF6EE7B7) else Color(0xFF065F46),
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                            doc.quickRevisionOneLiners.forEachIndexed { i, line ->
                                                Text(
                                                    text = "${i + 1}. $line",
                                                    color = textPrimary,
                                                    fontSize = 13.5.sp,
                                                    modifier = Modifier.padding(vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item { Spacer(modifier = Modifier.height(24.dp)) }
                        }
                    }
                }
            }
        }
    }
}
