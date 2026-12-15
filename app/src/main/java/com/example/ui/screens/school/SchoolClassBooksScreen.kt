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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.SchoolBookItem
import com.example.data.SchoolClassCatalog
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceGreenDark
import com.example.ui.theme.AceTextDark

/**
 * Displays all NCERT subjects and 2-column book cover cards for a selected Class (6-12),
 * matching the NCERT book shelf layout with real cover art.
 */
@Composable
fun SchoolClassBooksScreen(
    classCatalog: SchoolClassCatalog,
    onBack: () -> Unit,
    onSelectBook: (SchoolBookItem) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var isSearchVisible by remember { mutableStateOf(false) }

    val filteredGroups = remember(classCatalog, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            classCatalog.subjectGroups
        } else {
            classCatalog.subjectGroups.mapNotNull { group ->
                val matched = group.books.filter { book ->
                    book.title.contains(q, ignoreCase = true) ||
                        book.englishTitle.contains(q, ignoreCase = true) ||
                        group.subjectHeader.contains(q, ignoreCase = true)
                }
                if (matched.isEmpty()) null else group.copy(books = matched)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF9FC))
            .statusBarsPadding()
    ) {
        // Top Header Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White,
            shadowElevation = 2.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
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
                            text = "${classCatalog.classTitle} Books",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = AceTextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${classCatalog.bookCount} NCERT Books • Hindi & English Notes",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = AceGreenDark
                        )
                    }
                    IconButton(onClick = {
                        isSearchVisible = !isSearchVisible
                        if (!isSearchVisible) searchQuery = ""
                    }) {
                        Icon(
                            imageVector = if (isSearchVisible) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Search Books",
                            tint = AceTextDark
                        )
                    }
                }

                if (isSearchVisible) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search book or subject...", fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AceGreen,
                            unfocusedBorderColor = Color(0xFFE2E8F0)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    )
                }
            }
        }

        if (filteredGroups.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "No matching books found",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                filteredGroups.forEach { group ->
                    item(key = "header_${group.subjectKey}") {
                        Text(
                            text = "${group.subjectHeader}:-",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = AceTextDark,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 6.dp)
                        )
                    }

                    val rowCount = (group.books.size + 1) / 2
                    items(
                        count = rowCount,
                        key = { rowIdx -> "row_${group.subjectKey}_$rowIdx" }
                    ) { rowIdx ->
                        val leftBook = group.books[rowIdx * 2]
                        val rightBook = group.books.getOrNull(rowIdx * 2 + 1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                SchoolBookCoverCard(
                                    book = leftBook,
                                    onClick = { onSelectBook(leftBook) }
                                )
                            }
                            if (rightBook != null) {
                                Box(modifier = Modifier.weight(1f)) {
                                    SchoolBookCoverCard(
                                        book = rightBook,
                                        onClick = { onSelectBook(rightBook) }
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun SchoolBookCoverCard(
    book: SchoolBookItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF6F2FB),
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, Color(0xFFEAE2F5))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                shadowElevation = 2.dp,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(0.73f)
            ) {
                val coverRequest = remember(context, book.coverAsset) {
                    ImageRequest.Builder(context)
                        .data(book.coverAsset)
                        .size(360, 480)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = coverRequest,
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = book.title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = AceTextDark,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "${book.chapterCount} Chapters",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF64748B)
            )
        }
    }
}
