package com.example.ui.screens.school

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FolderStructureSyncService
import com.example.data.SchoolBookItem
import com.example.data.SchoolBooksCatalogRepository
import com.example.data.SchoolChapterItem
import com.example.ui.screens.TestItem
import com.example.ui.screens.pdf.PdfViewerDialog
import com.example.ui.theme.AceGreenDark
import com.example.ui.theme.AceTextDark

private data class ActivePdfPreview(
    val url: String,
    val title: String
)

/**
 * Displays ordered NCERT chapter cards for a selected book, with quick `Get Tests` and `Notes`
 * buttons plus a chapter tap modal leading to chapter MCQs or Hindi/English PDF Notes.
 */
@Composable
fun SchoolBookChaptersScreen(
    classNumber: Int,
    book: SchoolBookItem,
    onBack: () -> Unit,
    onAttemptTest: (String) -> Unit
) {
    val cachedTests by FolderStructureSyncService.cachedApprovedTestItems.collectAsState()
    val chapterTestsMap = remember(classNumber, book.bookId, cachedTests) {
        SchoolBooksCatalogRepository.getTestsByChapterForBook(
            classNumber = classNumber,
            book = book,
            allCachedTests = cachedTests
        )
    }

    var actionChoiceChapter by remember { mutableStateOf<SchoolChapterItem?>(null) }
    var notesPickerChapter by remember { mutableStateOf<SchoolChapterItem?>(null) }
    var testsDialogChapter by remember { mutableStateOf<SchoolChapterItem?>(null) }
    var testsDialogItems by remember { mutableStateOf<List<TestItem>>(emptyList()) }
    var activePdf by remember { mutableStateOf<ActivePdfPreview?>(null) }

    fun openChapterTests(chapter: SchoolChapterItem) {
        testsDialogItems = chapterTestsMap[chapter.chapterId].orEmpty()
        testsDialogChapter = chapter
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF9FC))
            .statusBarsPadding()
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = AceTextDark
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AceTextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Class $classNumber • ${book.chapters.size} Chapters • Notes & Tests",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = AceGreenDark
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = book.chapters,
                key = { it.chapterId },
                contentType = { "school_chapter" }
            ) { chapter ->
                val matchedCount = chapterTestsMap[chapter.chapterId]?.size ?: 0
                ChapterActionCard(
                    chapter = chapter,
                    testCount = matchedCount,
                    onCardClick = { actionChoiceChapter = chapter },
                    onTestsClick = { openChapterTests(chapter) },
                    onNotesClick = { notesPickerChapter = chapter }
                )
            }

            item(key = "chapters_bottom_spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    actionChoiceChapter?.let { choiceChapter ->
        ChapterChoiceDialog(
            chapter = choiceChapter,
            onDismiss = { actionChoiceChapter = null },
            onSelectTests = {
                actionChoiceChapter = null
                openChapterTests(choiceChapter)
            },
            onSelectNotes = {
                actionChoiceChapter = null
                notesPickerChapter = choiceChapter
            }
        )
    }

    notesPickerChapter?.let { notesChapter ->
        ChapterNotesMediumDialog(
            book = book,
            chapter = notesChapter,
            onDismiss = { notesPickerChapter = null },
            onOpenPdf = { url, title ->
                notesPickerChapter = null
                activePdf = ActivePdfPreview(url = url, title = title)
            }
        )
    }

    testsDialogChapter?.let { testChap ->
        ChapterTestsDialog(
            chapter = testChap,
            tests = testsDialogItems,
            onDismiss = { testsDialogChapter = null },
            onAttemptTest = { testId ->
                testsDialogChapter = null
                onAttemptTest(testId)
            },
            onOpenNotesFallback = {
                testsDialogChapter = null
                notesPickerChapter = testChap
            }
        )
    }

    activePdf?.let { pdf ->
        PdfViewerDialog(
            pdfUrl = pdf.url,
            title = pdf.title,
            isDownloadable = false,
            onDismiss = { activePdf = null }
        )
    }
}

@Composable
private fun ChapterActionCard(
    chapter: SchoolChapterItem,
    testCount: Int,
    onCardClick: () -> Unit,
    onTestsClick: () -> Unit,
    onNotesClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCardClick),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF7F4FC),
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, Color(0xFFEAE2F5))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = chapter.unitLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF334155),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .widthIn(min = 68.dp)
                        .padding(end = 8.dp)
                )
                Text(
                    text = chapter.title,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark,
                    lineHeight = 20.sp,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFFF6D00), Color(0xFFFF8F00))
                            )
                        )
                        .clickable(onClick = onTestsClick)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (testCount > 0) "Get Tests ($testCount)" else "Get Tests",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF22C55E), Color(0xFF16A34A))
                            )
                        )
                        .clickable(onClick = onNotesClick)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Notes",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
