package com.example.ui.screens.school

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.example.data.SchoolBookItem
import com.example.data.SchoolBooksCatalogRepository

/**
 * Self-contained School Class flow: Class Books Grid -> Book Chapters -> Test / Hindi & English PDF Notes.
 */
@Composable
fun SchoolClassFlowScreen(
    classNumber: Int,
    onBack: () -> Unit,
    onAttemptTest: (String) -> Unit
) {
    val context = LocalContext.current
    val classCatalog = remember(classNumber) {
        SchoolBooksCatalogRepository.getClassCatalog(context, classNumber)
    }
    var selectedBook by remember(classNumber) { mutableStateOf<SchoolBookItem?>(null) }

    BackHandler {
        if (selectedBook != null) {
            selectedBook = null
        } else {
            onBack()
        }
    }

    if (classCatalog == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = "No books found for Class $classNumber", fontWeight = FontWeight.Bold)
        }
        return
    }

    AnimatedContent(
        targetState = selectedBook,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "school_book_flow"
    ) { activeBook ->
        if (activeBook == null) {
            SchoolClassBooksScreen(
                classCatalog = classCatalog,
                onBack = onBack,
                onSelectBook = { selectedBook = it }
            )
        } else {
            SchoolBookChaptersScreen(
                classNumber = classNumber,
                book = activeBook,
                onBack = { selectedBook = null },
                onAttemptTest = onAttemptTest
            )
        }
    }
}
