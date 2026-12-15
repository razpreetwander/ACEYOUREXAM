package com.example.ui.screens.school

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.example.data.SchoolBookItem
import com.example.data.SchoolBooksCatalogRepository
import com.example.data.SchoolClassCatalog
import com.example.ui.theme.AceGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    val initialCached = remember(classNumber) {
        SchoolBooksCatalogRepository.getCachedClassCatalog(classNumber)
    }
    var isCatalogLoaded by remember(classNumber, initialCached) {
        mutableStateOf(initialCached != null)
    }
    val classCatalog by produceState<SchoolClassCatalog?>(initialValue = initialCached, classNumber, context) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                SchoolBooksCatalogRepository.getClassCatalog(context, classNumber)
            }
            isCatalogLoaded = true
        }
    }
    var selectedBook by remember(classNumber) { mutableStateOf<SchoolBookItem?>(null) }

    BackHandler {
        if (selectedBook != null) {
            selectedBook = null
        } else {
            onBack()
        }
    }

    val activeCatalog = classCatalog
    if (activeCatalog == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (!isCatalogLoaded) {
                CircularProgressIndicator(color = AceGreen)
            } else {
                Text(text = "No books found for Class $classNumber", fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    AnimatedContent(
        targetState = selectedBook,
        transitionSpec = { fadeIn(androidx.compose.animation.core.tween(110)) togetherWith fadeOut(androidx.compose.animation.core.tween(90)) },
        label = "school_book_flow"
    ) { activeBook ->
        if (activeBook == null) {
            SchoolClassBooksScreen(
                classCatalog = activeCatalog,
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
