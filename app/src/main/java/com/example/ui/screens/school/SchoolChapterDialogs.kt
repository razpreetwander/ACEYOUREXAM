package com.example.ui.screens.school

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SchoolBookItem
import com.example.data.SchoolChapterItem
import com.example.ui.screens.TestItem
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceGreenDark
import com.example.ui.theme.AceTextDark

@Composable
internal fun ChapterChoiceDialog(
    chapter: SchoolChapterItem,
    onDismiss: () -> Unit,
    onSelectTests: () -> Unit,
    onSelectNotes: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Column {
                Text(
                    text = chapter.unitLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceGreenDark
                )
                Text(
                    text = chapter.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = AceTextDark
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onSelectTests),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFF7ED),
                    border = BorderStroke(1.dp, Color(0xFFFDBA74))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Quiz,
                            contentDescription = null,
                            tint = Color(0xFFEA580C),
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Chapter Tests", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AceTextDark)
                            Text("Practice chapter MCQs", fontSize = 12.sp, color = Color(0xFF64748B))
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = Color(0xFFEA580C),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onSelectNotes),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFF86EFAC))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = null,
                            tint = AceGreenDark,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Chapter Notes (PDF)", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AceTextDark)
                            Text("Hindi & English Medium PDFs", fontSize = 12.sp, color = Color(0xFF64748B))
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = AceGreenDark,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF64748B))
            }
        }
    )
}

@Composable
internal fun ChapterNotesMediumDialog(
    book: SchoolBookItem,
    chapter: SchoolChapterItem,
    onDismiss: () -> Unit,
    onOpenPdf: (url: String, title: String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Column {
                Text(
                    text = "${chapter.unitLabel} • Notes (PDF)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceGreenDark
                )
                Text(
                    text = chapter.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = AceTextDark
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PdfMediumOptionCard(
                    title = "English Medium Notes",
                    subtitle = "${chapter.enPages} Pages • In-App PDF",
                    badgeText = if (book.mediumMode == "SHARED") "Standard Edition" else "English PDF",
                    onClick = {
                        onOpenPdf(
                            chapter.enPdfAsset,
                            chapter.enTitle.ifBlank { "${chapter.unitLabel}: ${chapter.title}" }
                        )
                    }
                )
                PdfMediumOptionCard(
                    title = "Hindi Medium Notes",
                    subtitle = "${chapter.hiPages} Pages • In-App PDF",
                    badgeText = if (book.mediumMode == "SHARED") "Standard Edition" else "Hindi PDF",
                    onClick = {
                        onOpenPdf(
                            chapter.hiPdfAsset,
                            chapter.hiTitle.ifBlank { "${chapter.unitLabel}: ${chapter.title} (Hindi)" }
                        )
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF64748B))
            }
        }
    )
}

@Composable
internal fun ChapterTestsDialog(
    chapter: SchoolChapterItem,
    tests: List<TestItem>,
    onDismiss: () -> Unit,
    onAttemptTest: (String) -> Unit,
    onOpenNotesFallback: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = "${chapter.unitLabel} • Chapter Tests",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AceTextDark
            )
        },
        text = {
            if (tests.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = chapter.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = AceTextDark
                    )
                    Text(
                        text = "MCQ practice tests for this chapter will be added soon. You can study the Hindi & English PDF Notes meanwhile!",
                        fontSize = 13.sp,
                        color = Color(0xFF64748B),
                        lineHeight = 19.sp
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tests.forEach { t ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAttemptTest(t.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color(0xFFEA580C))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = AceTextDark)
                                    Text("${t.questions} Qs • ${t.duration}", fontSize = 11.5.sp, color = Color(0xFF64748B))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (tests.isEmpty()) {
                Button(
                    onClick = onOpenNotesFallback,
                    colors = ButtonDefaults.buttonColors(containerColor = AceGreen)
                ) {
                    Text("Open Notes")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF64748B))
            }
        }
    )
}

@Composable
private fun PdfMediumOptionCard(
    title: String,
    subtitle: String,
    badgeText: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFEF2F2),
        border = BorderStroke(1.dp, Color(0xFFFECACA))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFDC2626),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = AceTextDark
                )
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = Color(0xFF64748B)
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White
            ) {
                Text(
                    text = badgeText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFB91C1C),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
        }
    }
}
