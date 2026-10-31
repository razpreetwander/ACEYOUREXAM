package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AceCategoryVectorIcon
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

data class TestItem(
    val id: String,
    val title: String,
    val duration: String,
    val questions: Int,
    val isAttempted: Boolean,
    val isLocked: Boolean = false,
    val type: String = "Mock Test",
    val subject: String = "",
    val year: String = ""
)
)
)

@Composable
fun ExamTestsListScreen(
    examName: String,
    examIconType: String,
    onBack: () -> Unit,
    onAttemptTest: (String) -> Unit
) {
    var tests by remember { mutableStateOf<List<TestItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(examName) {
        isLoading = true
        Firebase.firestore.collection("tests")
            .whereEqualTo("status", "approved")
            .get()
            .addOnSuccessListener { result ->
                val fetched = result.mapNotNull { doc ->
                    val cat = doc.getString("category") ?: ""
                    // If examName is something specific like "SSC", check if category matches.
                    // If examName is "Mock Tests" or "Paid Courses", it might not have a strict category match.
                    // We will just do a simple case-insensitive check if it's a specific exam.
                    if (examName != "Mock Tests" && examName != "Paid Courses" && !cat.equals(examName, ignoreCase = true)) {
                        return@mapNotNull null
                    }
                    val type = doc.getString("testType") ?: doc.getString("type") ?: "Mock Test"
                    TestItem(
                        id = doc.id,
                        title = doc.getString("title") ?: doc.getString("name") ?: "Unnamed Test",
                        duration = doc.getString("duration") ?: "60 mins",
                        questions = doc.getLong("questionsCount")?.toInt() ?: (doc.get("questions") as? List<*>)?.size ?: 100,
                        isAttempted = false,
                        isLocked = false,
                        type = type
                    )
                }
                tests = fetched
                isLoading = false
            }
            .addOnFailureListener {
                isLoading = false
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AceBackground)
            .statusBarsPadding()
    ) {
        // App Bar
        Surface(
            color = Color.White,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = AceTextDark
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                
                // Icon next to title
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEFF6FF)),
                    contentAlignment = Alignment.Center
                ) {
                    AceCategoryVectorIcon(
                        iconType = examIconType,
                        modifier = Modifier.size(24.dp)
                    )
                }
                
                Spacer(modifier = Modifier.width(12.dp))
                
                Column {
                    Text(
                        text = examName,
                        fontFamily = MinecraftFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextPixel
                    )
                    Text(
                        text = "${tests.size} Available Tests",
                        fontSize = 12.sp,
                        color = AceTextMuted
                    )
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (isLoading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AceGreen)
                    }
                }
            } else if (tests.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No tests available for $examName yet.", color = AceTextMuted)
                    }
                }
            } else {
                val pyqTests = tests.filter { it.type.contains("PYQ", ignoreCase = true) || it.title.contains("PYQ", ignoreCase = true) || it.title.contains("Previous", ignoreCase = true) }
                val mockTests = tests.filter { !it.type.contains("PYQ", ignoreCase = true) && !it.title.contains("PYQ", ignoreCase = true) && !it.title.contains("Previous", ignoreCase = true) }

                if (mockTests.isNotEmpty()) {
                    item {
                        Text(
                            text = "Mock Tests",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextPixel,
                            modifier = Modifier.padding(bottom = 4.dp, top = 8.dp)
                        )
                    }
                    items(mockTests) { test ->
                        TestListItemCard(
                            test = test,
                            onClick = {
                                if (!test.isLocked) {
                                    onAttemptTest(test.id)
                                }
                            }
                        )
                    }
                }

                if (pyqTests.isNotEmpty()) {
                    item {
                        Text(
                            text = "Previous Year Questions (PYQ)",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextPixel,
                            modifier = Modifier.padding(bottom = 4.dp, top = if (mockTests.isNotEmpty()) 16.dp else 8.dp)
                        )
                    }
                    items(pyqTests) { test ->
                        TestListItemCard(
                            test = test,
                            onClick = {
                                if (!test.isLocked) {
                                    onAttemptTest(test.id)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TestListItemCard(
    test: TestItem,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = ButtonDefaults.outlinedButtonBorder.copy(
            brush = androidx.compose.ui.graphics.SolidColor(Color(0xFFE2E8F0)),
            width = 1.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !test.isLocked, onClick = onClick)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (test.isLocked) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Locked",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = test.title,
                        fontFamily = MinecraftFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (test.isLocked) Color(0xFF94A3B8) else AceTextDark
                    )
                }
                
                Spacer(modifier = Modifier.height(6.dp))
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "Duration",
                        tint = AceTextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = test.duration,
                        fontSize = 12.sp,
                        color = AceTextMuted
                    )
                    
                    Spacer(modifier = Modifier.width(12.dp))
                    
                    Text(
                        text = "•",
                        fontSize = 12.sp,
                        color = AceTextMuted
                    )
                    
                    Spacer(modifier = Modifier.width(12.dp))
                    
                    Text(
                        text = "${test.questions} Qs",
                        fontSize = 12.sp,
                        color = AceTextMuted
                    )
                }
            }
            
            Spacer(modifier = Modifier.width(12.dp))
            
            if (test.isLocked) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF1F5F9)
                ) {
                    Text(
                        text = "Unlock",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            } else if (test.isAttempted) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFFF7ED),
                    border = ButtonDefaults.outlinedButtonBorder.copy(
                        brush = androidx.compose.ui.graphics.SolidColor(AceOrange),
                        width = 1.dp
                    )
                ) {
                    Text(
                        text = "Reattempt",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceOrange,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AceGreen
                ) {
                    Text(
                        text = "Attempt",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
