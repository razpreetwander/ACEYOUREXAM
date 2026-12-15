package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import com.example.ui.components.EntranceStyle
import com.example.ui.components.StaggeredEntrance
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.AdBanner
import com.example.data.AppRepository
import com.example.data.NoticeItem
import com.example.ui.components.bouncyClick
import com.example.ui.theme.*

// Helper function to send email feedback to xsupream@gmail.com
fun sendFeedbackEmail(context: Context, subject: String = "AceYourExam Feedback & Query") {
    try {
        val uri = Uri.parse(
            "mailto:xsupream@gmail.com?subject=${Uri.encode(subject)}&body=${
                Uri.encode("Hello AceYourExam Team,\n\nI want to share the following query/feedback:\n\n")
            }"
        )
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf("xsupream@gmail.com"))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, "Hello AceYourExam Team,\n\nI want to share the following query/feedback:\n\n")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Please email us directly at xsupream@gmail.com", Toast.LENGTH_LONG).show()
    }
}

// Direct pre-written email helper for Help Center topics to xsupream@gmail.com
fun sendSupportTopicEmail(
    context: Context,
    topicType: String,
    userName: String,
    userHandle: String,
    userEmail: String
) {
    val cleanUsername = userHandle.ifBlank { userName }.ifBlank { "Student" }
    val cleanEmail = userEmail.ifBlank { "Not linked" }

    val (subject, bodyIntro) = when (topicType) {
        "technical" -> {
            "Technical / Material Issue - $cleanUsername" to
                "Hello AceYourExam Support Team,\n\nI am facing a technical / study material issue in the app.\n\n" +
                "--- User Details ---\n" +
                "App Username: $cleanUsername\n" +
                "Full Name: $userName\n" +
                "User Email: $cleanEmail\n" +
                "Issue Category: Technical / Material Issue\n" +
                "--------------------\n\n" +
                "Please describe the issue below:\n"
        }
        "passkey" -> {
            "Passkey Recovery Request - $cleanUsername" to
                "Hello AceYourExam Support Team,\n\nI need help recovering my Passkey / Account access.\n\n" +
                "--- User Details ---\n" +
                "App Username: $cleanUsername\n" +
                "Full Name: $userName\n" +
                "User Email: $cleanEmail\n" +
                "Issue Category: Passkey Recovery\n" +
                "--------------------\n\n" +
                "Additional details (if any):\n"
        }
        else -> {
            "Have an Idea / Suggestion - $cleanUsername" to
                "Hello AceYourExam Team,\n\nI have a new idea / feature suggestion for AceYourExam!\n\n" +
                "--- User Details ---\n" +
                "App Username: $cleanUsername\n" +
                "Full Name: $userName\n" +
                "User Email: $cleanEmail\n" +
                "Topic: Have an Idea?\n" +
                "--------------------\n\n" +
                "My Idea / Suggestion:\n"
        }
    }

    try {
        val mailtoUri = Uri.parse(
            "mailto:xsupream@gmail.com?subject=${Uri.encode(subject)}&body=${Uri.encode(bodyIntro)}"
        )
        val sendToIntent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf("xsupream@gmail.com"))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, bodyIntro)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(sendToIntent)
    } catch (e: Exception) {
        try {
            val fallbackIntent = Intent(Intent.ACTION_SEND).apply {
                type = "message/rfc822"
                putExtra(Intent.EXTRA_EMAIL, arrayOf("xsupream@gmail.com"))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, bodyIntro)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(fallbackIntent, "Send Support Email"))
        } catch (_: Exception) {
            Toast.makeText(context, "Please email xsupream@gmail.com", Toast.LENGTH_LONG).show()
        }
    }
}

// Helper to open WhatsApp
fun openWhatsApp(context: Context, phone: String = "+919876543210") {
    try {
        val message = "Hello AceYourExam Support, I need help with my exam preparation app."
        val url = "https://api.whatsapp.com/send?phone=$phone&text=${Uri.encode(message)}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "WhatsApp not installed. Please email xsupreme@gmail.com", Toast.LENGTH_LONG).show()
    }
}

// Helper to open social web URLs
fun openWebUrl(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Cannot open URL: $url", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Official Notice Board Screen
 */
/**
 * Official Notice Board Screen with Real-Time Updates from Firebase
 */
@Composable
fun NoticeBoardScreen(
    repository: AppRepository,
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val notices by repository.noticesFlow.collectAsState()
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedNoticeForPopup by remember { mutableStateOf<NoticeItem?>(null) }

    // Fixed 4 tabs: All, Test, Folder (instead of Exam), Notice
    val categories = remember {
        listOf("All", "Test", "Folder", "Notice")
    }

    fun mapNoticeTabCategory(rawCat: String): String {
        val lower = rawCat.trim().lowercase()
        return when {
            lower.contains("test") || lower.contains("mock") || lower.contains("quiz") -> "Test"
            lower.contains("folder") || lower.contains("exam") || lower.contains("batch") -> "Folder"
            else -> "Notice"
        }
    }

    val filteredNotices = remember(notices, selectedCategory) {
        if (selectedCategory == "All") notices
        else notices.filter { mapNoticeTabCategory(it.category).equals(selectedCategory, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF1F5F9))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // ================= TOP APP BAR =================
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(1.2.dp, Color(0xFFE2E8F0), CircleShape)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = AceTextDark,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Official Notice Board",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = AceTextDark
                )
                Text(
                    text = "Live notices, test uploads & folder updates",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }

            // Live Indicator & Count Badge
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFDCFCE7),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF16A34A))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "LIVE • ${filteredNotices.size}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF166534)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // ================= 3D TACTILE CATEGORY FILTER CHIPS =================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                val isSelected = selectedCategory.equals(cat, ignoreCase = true)
                val countForCat = if (cat == "All") notices.size else notices.count {
                    mapNoticeTabCategory(it.category).equals(cat, ignoreCase = true)
                }
                Box(
                    modifier = Modifier
                        .padding(bottom = 3.dp)
                        .bouncyClick { selectedCategory = cat }
                ) {
                    // 3D Bottom Bevel Shadow
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .offset(y = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) Color(0xFF166534) else Color(0xFFCBD5E1))
                    )

                    // Top Face
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) AceGreenDark else Color.White,
                        border = androidx.compose.foundation.BorderStroke(
                            1.2.dp,
                            if (isSelected) AceGreenDark else Color(0xFFE2E8F0)
                        )
                    ) {
                        Text(
                            text = if (countForCat > 0) "$cat ($countForCat)" else cat,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isSelected) Color.White else Color(0xFF334155),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // ================= NOTICES LIST =================
        if (filteredNotices.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                // 3D Empty Card
                Box(modifier = Modifier.fillMaxWidth(0.92f)) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .offset(y = 4.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFFCBD5E1))
                    )
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF1F5F9)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = null,
                                    tint = Color(0xFF64748B),
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "No Notices in '$selectedCategory'",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "New tests, study folders, and announcements will appear here automatically.",
                                fontSize = 12.5.sp,
                                color = Color(0xFF64748B),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(filteredNotices, key = { _, notice -> notice.id }) { idx, notice ->
                    val isUrgent = notice.isUrgent
                    val normalizedCategory = mapNoticeTabCategory(notice.category)
                    val categoryUpper = normalizedCategory.uppercase()

                    // Determine Category Icon & Palette
                    val (categoryIcon, categoryBg, categoryFg) = when {
                        categoryUpper == "TEST" ->
                            Triple(Icons.Default.Quiz, Color(0xFFDCFCE7), Color(0xFF166534))
                        categoryUpper == "FOLDER" ->
                            Triple(Icons.Default.Folder, Color(0xFFE0F2FE), Color(0xFF0369A1))
                        isUrgent ->
                            Triple(Icons.Default.WarningAmber, Color(0xFFFFE4E6), Color(0xFFBE123C))
                        else ->
                            Triple(Icons.Default.Campaign, Color(0xFFEDE9FE), Color(0xFF6D28D9))
                    }

                    StaggeredEntrance(
                        index = idx,
                        style = EntranceStyle.DECK_DROP,
                        triggerKey = "${selectedCategory}_${notice.id}"
                    ) {
                        // 3D Elevated Card ("Ubhra Hua Sa Mst")
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp)
                                .bouncyClick { selectedNoticeForPopup = notice }
                        ) {
                            // Extruded Bottom Bevel Shadow
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .offset(y = 4.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        if (isUrgent) Color(0xFFFCA5A5)
                                        else Color(0xFFCBD5E1)
                                    )
                            )

                            // Top Card Surface
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White,
                                border = androidx.compose.foundation.BorderStroke(
                                    if (isUrgent) 1.8.dp else 1.2.dp,
                                    if (isUrgent) Color(0xFFF87171) else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    // Top Header Row: Category Badge + Urgent Tag + Date
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .padding(end = 8.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = categoryBg,
                                                border = androidx.compose.foundation.BorderStroke(1.dp, categoryFg.copy(alpha = 0.25f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = categoryIcon,
                                                        contentDescription = null,
                                                        tint = categoryFg,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = normalizedCategory.uppercase(),
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = categoryFg,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                            if (isUrgent) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = Color(0xFFDC2626)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Bolt,
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(2.dp))
                                                        Text(
                                                            text = "URGENT",
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Black,
                                                            color = Color.White,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Date Stamp Chip
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFFF1F5F9)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.Schedule,
                                                    contentDescription = null,
                                                    tint = Color(0xFF64748B),
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = notice.date,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color(0xFF64748B),
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Notice Title
                                    Text(
                                        text = notice.title,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AceTextDark,
                                        lineHeight = 22.sp
                                    )

                                    // Notice Description Preview
                                    if (notice.description.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = notice.description,
                                            fontSize = 13.sp,
                                            color = Color(0xFF475569),
                                            lineHeight = 19.sp,
                                            maxLines = 3
                                        )
                                    }

                                    // Actions Bar (View Notice Details Popup Button + Share)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    HorizontalDivider(color = Color(0xFFF1F5F9))
                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Always show 3D Tactile "View Notice Details" Button -> opens Popup Modal
                                        Box(
                                            modifier = Modifier
                                                .padding(bottom = 2.dp)
                                                .bouncyClick {
                                                    selectedNoticeForPopup = notice
                                                }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .matchParentSize()
                                                    .offset(y = 2.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFF166534))
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = AceGreenDark
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Visibility,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "View Notice Details",
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                }
                                            }
                                        }

                                        // Share Notice Button
                                        IconButton(
                                            onClick = {
                                                try {
                                                    val sendIntent = Intent().apply {
                                                        action = Intent.ACTION_SEND
                                                        putExtra(
                                                            Intent.EXTRA_TEXT,
                                                            "*${notice.title}*\n\n${notice.description}${if (!notice.link.isNullOrBlank()) "\n\nLink: ${notice.link}" else ""}"
                                                        )
                                                        type = "text/plain"
                                                    }
                                                    val shareIntent = Intent.createChooser(sendIntent, "Share Notice")
                                                    shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    context.startActivity(shareIntent)
                                                } catch (_: Exception) {}
                                            },
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFF1F5F9))
                                        ) {
                                            Icon(
                                                Icons.Default.Share,
                                                contentDescription = "Share Notice",
                                                tint = Color(0xFF475569),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ================= NOTICE DETAILS POPUP MODAL =================
    val popupNotice = selectedNoticeForPopup
    if (popupNotice != null) {
        val normCat = mapNoticeTabCategory(popupNotice.category)
        val (catIcon, catBg, catFg) = when (normCat.uppercase()) {
            "TEST" -> Triple(Icons.Default.Quiz, Color(0xFFDCFCE7), Color(0xFF166534))
            "FOLDER" -> Triple(Icons.Default.Folder, Color(0xFFE0F2FE), Color(0xFF0369A1))
            else -> Triple(Icons.Default.Campaign, Color(0xFFEDE9FE), Color(0xFF6D28D9))
        }

        Dialog(
            onDismissRequest = { selectedNoticeForPopup = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(bottom = 5.dp)
            ) {
                // 3D Bottom Bevel
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(y = 5.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF94A3B8))
                )

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White,
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .padding(20.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        // Modal Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = catBg,
                                border = androidx.compose.foundation.BorderStroke(1.dp, catFg.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = catIcon,
                                        contentDescription = null,
                                        tint = catFg,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = normCat.uppercase(),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Black,
                                        color = catFg
                                    )
                                }
                            }

                            IconButton(
                                onClick = { selectedNoticeForPopup = null },
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF1F5F9))
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = Color(0xFF475569),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Date & Urgent status
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Schedule,
                                contentDescription = null,
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = popupNotice.date,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF64748B)
                            )
                            if (popupNotice.isUrgent) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFDC2626)
                                ) {
                                    Text(
                                        text = "URGENT",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Full Notice Title
                        Text(
                            text = popupNotice.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = AceTextDark,
                            lineHeight = 24.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = Color(0xFFE2E8F0))
                        Spacer(modifier = Modifier.height(12.dp))

                        // Full Description Box
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF8FAFC),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = popupNotice.description.ifBlank { "No additional details provided for this notice." },
                                fontSize = 14.sp,
                                color = Color(0xFF334155),
                                lineHeight = 21.sp,
                                modifier = Modifier.padding(14.dp)
                            )
                        }

                        // Optional External Link Button if HTTP link is attached
                        val validUrl = popupNotice.link?.takeIf {
                            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
                        }
                        if (validUrl != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validUrl)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "Opening: $validUrl", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    Icons.Default.OpenInNew,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Open Official Link ↗",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Bottom Action Buttons (Share + Close)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    try {
                                        val sendIntent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "*${popupNotice.title}*\n\n${popupNotice.description}${if (validUrl != null) "\n\nLink: $validUrl" else ""}"
                                            )
                                            type = "text/plain"
                                        }
                                        val shareIntent = Intent.createChooser(sendIntent, "Share Notice")
                                        shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(shareIntent)
                                    } catch (_: Exception) {}
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share", fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = { selectedNoticeForPopup = null },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AceGreenDark),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Close", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated Video Sessions Screen loaded from Firebase `video_sessions`
 * Tapping any video card immediately opens the video link in YouTube / browser!
 */
@Composable
fun VideoSessionsScreen(
    repository: AppRepository,
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val videos by repository.videoSessions.collectAsState()
    val context = LocalContext.current
    var selectedSubject by remember { mutableStateOf("All") }

    val subjects = remember(videos) {
        listOf("All") + videos.map { it.subject }.distinct().filter { it.isNotBlank() }
    }

    val filteredVideos = remember(videos, selectedSubject) {
        if (selectedSubject == "All") videos
        else videos.filter { it.subject.equals(selectedSubject, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AceTextDark)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Video Sessions",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark
                )
                Text(
                    text = "Live lectures, concept drills & solution videos",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFEF3C7)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayCircle,
                        contentDescription = null,
                        tint = Color(0xFFB45309),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${videos.size} Videos",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFB45309)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Subject filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            subjects.forEach { subj ->
                val isSelected = selectedSubject.equals(subj, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) AceGreenDark else Color.White,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isSelected) AceGreenDark else Color(0xFFE2E8F0)
                    ),
                    modifier = Modifier.clickable { selectedSubject = subj }
                ) {
                    Text(
                        text = subj,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color.White else Color(0xFF475569),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (filteredVideos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.PlayLesson,
                        contentDescription = null,
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No video sessions added yet",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF64748B)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "New video sessions will appear here as soon as they are added to Cloud.",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(filteredVideos, key = { _, video -> video.id }) { idx, video ->
                    val openVideo = {
                        val url = video.videoUrl
                        if (url.isNotBlank()) {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                Toast.makeText(context, "Opening: $url", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "No video URL specified", Toast.LENGTH_SHORT).show()
                        }
                    }

                    StaggeredEntrance(
                        index = idx,
                        style = EntranceStyle.DECK_DROP,
                        triggerKey = video.id
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openVideo() },
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            shadowElevation = 3.dp,
                            border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFFE2E8F0))
                        ) {
                            Column {
                                // Video Thumbnail Box with Play Overlay
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .background(Color(0xFF0F172A)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (video.thumbnailUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = video.thumbnailUrl,
                                            contentDescription = video.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.35f))
                                        )
                                    }

                                    // Large Play Icon Button
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(Color.Red.copy(alpha = 0.9f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Play Video",
                                            tint = Color.White,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }

                                    // Duration pill
                                    if (video.duration.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color.Black.copy(alpha = 0.75f),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(10.dp)
                                        ) {
                                            Text(
                                                text = video.duration,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                // Info details
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFFEFF6FF)
                                        ) {
                                            Text(
                                                text = video.subject.uppercase(),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF1D4ED8),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }

                                        if (video.instructor.isNotBlank()) {
                                            Text(
                                                text = "By ${video.instructor}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFF64748B)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = video.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AceTextDark,
                                        lineHeight = 20.sp
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Button(
                                        onClick = { openVideo() },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AceGreenDark
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Watch Lecture Now", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Help and Support Screen with Direct Email, WhatsApp, and Chat
 */
@Composable
fun SupportScreen(
    repository: com.example.data.AppRepository? = null,
    onNavigateToChat: () -> Unit = {},
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val context = LocalContext.current
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var feedbackInitialCategory by remember { mutableStateOf("Technical Issue") }

    if (showFeedbackDialog) {
        ShareFeedbackDialog(
            initialCategory = feedbackInitialCategory,
            repository = repository,
            onDismiss = { showFeedbackDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFBFBF9))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AceTextDark)
            }
            Text(
                text = "Help & Support",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = AceTextDark
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Hero Card ("We're Here to Help!")
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFFDCFCE7),
            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF86EFAC))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SupportAgent,
                        contentDescription = "Support",
                        tint = AceGreenDark,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "We're Here to Help",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Reach out for technical help, account questions, or study content.",
                        fontSize = 12.sp,
                        color = Color(0xFF15803D),
                        lineHeight = 16.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Support Options",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = AceTextDark
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 3 Support Category Cards
        SupportCategoryOptionCard(
            title = "Technical Issue",
            subtitle = "Get help with app bugs, crashes, or performance.",
            buttonLabel = "Report a Bug",
            icon = Icons.Default.Build,
            iconTint = Color(0xFF0F4739),
            onClick = {
                feedbackInitialCategory = "Technical Issue"
                showFeedbackDialog = true
            }
        )

        Spacer(modifier = Modifier.height(10.dp))

        SupportCategoryOptionCard(
            title = "Account & Billing",
            subtitle = "Assistance with login, profile sync, or subscriptions.",
            buttonLabel = "Manage Account",
            icon = Icons.Default.ManageAccounts,
            iconTint = Color(0xFF0F4739),
            onClick = {
                feedbackInitialCategory = "Account & Sync"
                showFeedbackDialog = true
            }
        )

        Spacer(modifier = Modifier.height(10.dp))

        SupportCategoryOptionCard(
            title = "Academic Content",
            subtitle = "Questions about study materials, tests, or answers.",
            buttonLabel = "Ask a Question",
            icon = Icons.Default.MenuBook,
            iconTint = Color(0xFF0F4739),
            onClick = {
                feedbackInitialCategory = "Academic Content"
                showFeedbackDialog = true
            }
        )

        if (!com.example.data.LocalModeConfig.OFFLINE_CATALOG_ONLY) {
            Spacer(modifier = Modifier.height(18.dp))

            // Admin Carousel Banner & AdMob Ad Configuration
            val adBanners by repository?.adBanners?.collectAsState() ?: remember { mutableStateOf(emptyList()) }
            var showBannerManagerDialog by remember { mutableStateOf(false) }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFFAF5FF),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE9D5FF))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF3E8FF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.ViewCarousel,
                                    contentDescription = "Hero Banners",
                                    tint = Color(0xFF7E22CE),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Admin Carousel & Ads Studio",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF581C87)
                                )
                                Text(
                                    text = "Slot 1 & 3: Custom Pictures • Slot 2 & 4: AdMob Ads",
                                    fontSize = 11.sp,
                                    color = Color(0xFF9333EA)
                                )
                            }
                        }

                        Button(
                            onClick = { showBannerManagerDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7E22CE)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Manage", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 4-Slot Status Badges
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFEDE9FE)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("1. Picture", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6B21A8), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                Text(adBanners.getOrNull(0)?.title?.take(12) ?: "Admin #1", fontSize = 9.sp, color = Color(0xFF7E22CE), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("2. AdMob", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                Text("Banner Ad", fontSize = 9.sp, color = Color(0xFFB45309), maxLines = 1, softWrap = false)
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFEDE9FE)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("3. Picture", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6B21A8), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                Text(adBanners.getOrNull(1)?.title?.take(12) ?: "Admin #2", fontSize = 9.sp, color = Color(0xFF7E22CE), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("4. AdMob", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                Text("Banner Ad", fontSize = 9.sp, color = Color(0xFFB45309), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            if (showBannerManagerDialog && repository != null) {
                AdminBannerManagerDialog(
                    repository = repository,
                    onDismiss = { showBannerManagerDialog = false }
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Connect With Us",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = AceTextDark
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 1. Email Support (xsupreme@gmail.com)
        SupportActionCard(
            title = "Email Academic Support",
            subtitle = "xsupreme@gmail.com (Fast response within 2 hours)",
            icon = Icons.Default.Email,
            iconTint = Color(0xFFDC2626),
            actionText = "Send Email",
            onClick = { sendFeedbackEmail(context, "Student Query for AceYourExam") }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 2. WhatsApp Support
        SupportActionCard(
            title = "WhatsApp Helpdesk",
            subtitle = "Chat with our support executive on WhatsApp",
            icon = Icons.Default.Chat,
            iconTint = Color(0xFF16A34A),
            actionText = "Open WhatsApp",
            onClick = { openWhatsApp(context) }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 3. In-App Discussion Chat
        SupportActionCard(
            title = "In-App Aspirant Forum",
            subtitle = "Post your query in Doubt Clearing & Strategy Chat rooms",
            icon = Icons.Default.Forum,
            iconTint = Color(0xFF2563EB),
            actionText = "Open Chat",
            onClick = onNavigateToChat
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Share Feedback Button
        Button(
            onClick = { sendFeedbackEmail(context, "Direct App Feedback & Improvement Ideas") },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AceGreen)
        ) {
            Icon(Icons.Default.RateReview, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Submit App Feedback (xsupreme@gmail.com)",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = {
                try {
                    val intent = android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://xsupreme.world/#feedback")
                    ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
                    context.startActivity(intent)
                } catch (_: Exception) {}
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.5.dp, AceGreenDark)
        ) {
            Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = AceGreenDark)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Feedback via Website (xsupreme.world)",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = AceGreenDark
            )
        }

        Spacer(modifier = Modifier.height(30.dp))
    }
}

@Composable
private fun SupportActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    actionText: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        lineHeight = 15.sp
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFF1F5F9)
            ) {
                Text(
                    text = actionText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Single-Page Help Center / FAQs Screen
 * Completely replaces old layout and eliminates "Diary of Uncle".
 */
@Composable
fun FaqScreen(
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val faqSections = remember {
        listOf(
            "1. How do I get started & select my Target Exam?" to
                "Tap on your profile card or the main top category on the home screen. You can choose from Competitive Exams (SSC, Railway, Defence, UPSC, etc.), Skills, College/University, or School Education (Classes 1 to 12). Your dashboard immediately customizes tests for that goal.",
            "2. How do I attempt Mock Tests and PYQs?" to
                "Go to the Tests tab or tap any exam card. You will see three organized options: 'Full Length Mock Tests', 'Practice & Short Tests', and 'PYQs'. Tap 'Start Test' on any test card to begin with full timed navigation.",
            "3. How do I switch question language (Hindi / English / Punjabi)?" to
                "Each test card features a quick language selector right under the test description. You can also switch languages on the instruction screen or in real-time during an active test using the top header language toggle.",
            "4. How does the Test Submission & Result Analysis work?" to
                "When you reach the last question or tap Submit, a detailed confirmation popup appears displaying Attempted, Unattempted, and Marked for Review counts. If the timer runs out, the test is auto-submitted automatically. Results show Total Marks, Obtained Marks, Accuracy %, Negative marks, Subject-wise weak/strong indicators, and Top 3 comparison bars (You vs Average Student vs Topper).",
            "5. How do I read Subject Notes without external downloads?" to
                "Tap on any subject like Geography to open Subject-wise Study. Under the 'Notes' tab, choose any chapter to open the built-in, secure document reader. It displays the exact backend text cleanly with no downloads or edits allowed.",
            "6. How do Paid Tests & Courses work?" to
                "From the Home screen, tap 'Paid Tests & Courses'. You can browse verified premium test series organized by exam (SSC, Railway, Banking, Defence) with clear pricing, test counts, and seamless unlocking.",
            "7. How does the Daily Study Streak & Rest Days work?" to
                "Each day you study or complete a test session, your 3D animated flame streak advances. You are granted 2 Rest Days per week so that resting does not break your continuous streak.",
            "8. How is the All India Leaderboard calculated?" to
                "The Leaderboard ranks students across the nation based on actual test scores and accuracy. The podium displays 1st, 2nd, and 3rd rankers, while your profile tracks your distance and points needed to break into the Top 100.",
            "9. How do I edit my Name, Username, and Profile?" to
                "Open the 'You' (Profile) tab. Tap directly on your Name to edit it, or tap your Username to customize your handle. Tap 'Change Exam' to update your target goal at any time.",
            "10. How do I use the Study Chat system?" to
                "Open the Chat tab to join focused study discussion rooms. You can send messages, reply to specific student queries, and add emoji reactions (👍, ❤️, 💡, 🔥).",
            "11. How do I configure Lesson Reminders?" to
                "On the Profile screen, open 'Lesson Reminders'. You can enable daily reminder notifications and set the exact hour and minute you want to be alerted for your study routine.",
            "12. How do I share Feedback or get Help?" to
                "Tap 'Share Feedback' or 'Help and Support' to email our academic team directly at xsupreme@gmail.com, or use the WhatsApp helpdesk button."
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFBFBF9))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AceTextDark)
            }
            Column {
                Text(
                    text = "Help Center & FAQs",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark
                )
                Text(
                    text = "Step-by-step guide to using all AceYourExam features",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        faqSections.forEachIndexed { idx, (question, answer) ->
            var expanded by remember { mutableStateOf(false) }
            StaggeredEntrance(
                index = idx,
                style = EntranceStyle.GLIDE_GENTLE,
                triggerKey = question
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clickable { expanded = !expanded },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (expanded) AceGreen else Color(0xFFE2E8F0)),
                    shadowElevation = 1.dp
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = question,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (expanded) AceGreenDark else AceTextDark,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = if (expanded) AceGreen else Color(0xFF94A3B8)
                            )
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column {
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = Color(0xFFF1F5F9))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = answer,
                                    fontSize = 13.sp,
                                    color = Color(0xFF475569),
                                    lineHeight = 19.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(30.dp))
    }
}

/**
 * Follow Us Screen with Custom Vector Brand Logos (No Random Emojis)
 */
@Composable
fun FollowUsScreen(
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFBFBF9))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AceTextDark)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Follow us",
                fontFamily = MinecraftFontFamily,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = AceTextDark
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 3D Green Tactile Buttons matching support_p02.png (Website, YouTube, Instagram, Facebook, Telegram)
        val quickPlatforms = listOf(
            Triple("Website", "https://aceyourexam.com", Icons.Default.Language),
            Triple("YouTube", "https://youtube.com", Icons.Default.PlayCircleFilled),
            Triple("Instagram", "https://instagram.com", Icons.Default.CameraAlt),
            Triple("Facebook", "https://facebook.com", Icons.Default.Public),
            Triple("Telegram", "https://t.me", Icons.Default.Send)
        )

        quickPlatforms.forEach { (label, url, iconVec) ->
            com.example.ui.components.Tactile3DButton(
                text = label,
                icon = iconVec,
                onClick = { openWebUrl(context, url) },
                baseColor = AceGreen,
                shadowColor = AceGreenDark,
                height = 54.dp,
                shapeRadius = 26.dp,
                fontSize = 18.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Official Community Channels",
            fontFamily = MinecraftFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = AceTextDark
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 1. Telegram
        SocialChannelRow(
            platformName = "Telegram Channel",
            followersCount = "125K Members • Daily Quizzes & Notes",
            brandType = "telegram",
            url = "https://t.me",
            onClick = { openWebUrl(context, "https://t.me") }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 2. YouTube
        SocialChannelRow(
            platformName = "YouTube Channel",
            followersCount = "340K Subscribers • Free Video Classes",
            brandType = "youtube",
            url = "https://youtube.com",
            onClick = { openWebUrl(context, "https://youtube.com") }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 3. X / Twitter
        SocialChannelRow(
            platformName = "X / Twitter",
            followersCount = "45K Followers • Exam News & Timetable",
            brandType = "x_twitter",
            url = "https://x.com",
            onClick = { openWebUrl(context, "https://x.com") }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 4. Instagram
        SocialChannelRow(
            platformName = "Instagram",
            followersCount = "85K Followers • Daily Study Motivation",
            brandType = "instagram",
            url = "https://instagram.com",
            onClick = { openWebUrl(context, "https://instagram.com") }
        )

        Spacer(modifier = Modifier.height(30.dp))
    }
}

@Composable
private fun SocialChannelRow(
    platformName: String,
    followersCount: String,
    brandType: String,
    url: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                // Custom drawn vector logo
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF8FAFC)),
                    contentAlignment = Alignment.Center
                ) {
                    SocialVectorLogo(brandType = brandType, modifier = Modifier.size(24.dp))
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = platformName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = followersCount,
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFDCFCE7)
            ) {
                Text(
                    text = "Follow",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceGreenDark,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun SocialVectorLogo(brandType: String, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        when (brandType) {
            "x_twitter" -> {
                // Official stylised X
                drawLine(Color(0xFF0F172A), Offset(w * 0.15f, h * 0.15f), Offset(w * 0.85f, h * 0.85f), strokeWidth = w * 0.18f)
                drawLine(Color(0xFF0F172A), Offset(w * 0.85f, h * 0.15f), Offset(w * 0.15f, h * 0.85f), strokeWidth = w * 0.18f)
            }
            "youtube" -> {
                // Red rounded rectangle + white triangle
                drawRoundRect(
                    color = Color(0xFFDC2626),
                    topLeft = Offset(w * 0.05f, h * 0.2f),
                    size = Size(w * 0.9f, h * 0.6f),
                    cornerRadius = CornerRadius(w * 0.18f, w * 0.18f)
                )
                val playPath = Path().apply {
                    moveTo(w * 0.42f, h * 0.35f)
                    lineTo(w * 0.65f, h * 0.5f)
                    lineTo(w * 0.42f, h * 0.65f)
                    close()
                }
                drawPath(playPath, color = Color.White)
            }
            "telegram" -> {
                // Telegram paper airplane in cyan circle
                drawCircle(color = Color(0xFF0F4739), radius = w * 0.48f, center = Offset(w * 0.5f, h * 0.5f))
                val plane = Path().apply {
                    moveTo(w * 0.25f, h * 0.5f)
                    lineTo(w * 0.75f, h * 0.28f)
                    lineTo(w * 0.60f, h * 0.72f)
                    lineTo(w * 0.45f, h * 0.58f)
                    close()
                }
                drawPath(plane, color = Color.White)
            }
            "instagram" -> {
                // Gradient camera icon
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFFEC4899), Color(0xFF8B5CF6))),
                    topLeft = Offset(w * 0.08f, h * 0.08f),
                    size = Size(w * 0.84f, h * 0.84f),
                    cornerRadius = CornerRadius(w * 0.22f, w * 0.22f)
                )
                drawCircle(color = Color.White, radius = w * 0.22f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(width = w * 0.08f))
                drawCircle(color = Color.White, radius = w * 0.05f, center = Offset(w * 0.72f, h * 0.28f))
            }
        }
    }
}

/**
 * Admin Carousel Banner & Google AdMob Studio Dialog
 */
@Composable
fun AdminBannerManagerDialog(
    repository: AppRepository,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val adBanners by repository.adBanners.collectAsState()

    var editingBanner by remember { mutableStateOf<AdBanner?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    var inputTitle by remember { mutableStateOf("") }
    var inputSubtitle by remember { mutableStateOf("") }
    var inputImageUrl by remember { mutableStateOf("") }
    var inputBadge by remember { mutableStateOf("LIVE NOW") }
    var inputAction by remember { mutableStateOf("mock_tests") }
    var targetSlot by remember { mutableStateOf(1) } // 1 or 3

    val presetImages = listOf(
        "https://images.unsplash.com/photo-1434030216411-0b793f4b4173?w=800" to "Study Desk & Books",
        "https://images.unsplash.com/photo-1513258496099-48168024aec0?w=800" to "Scholarship Exam",
        "https://images.unsplash.com/photo-1497633762265-9d179a990aa6?w=800" to "UPSC & Civil Services",
        "https://images.unsplash.com/photo-1580582932707-520aed937b7b?w=800" to "Classroom & High Score"
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(vertical = 12.dp),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Admin Banner & Ads Studio",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark
                        )
                        Text(
                            text = "Configure Home Carousel Pictures & AdMob",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color(0xFFE2E8F0))

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. Structure Overview Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFAF5FF),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE9D5FF)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "📌 Carousel Slide Configuration (4 Slides Total)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF6B21A8)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "• Slide 1: Admin Banner #1 (Custom Picture / Title)\n• Slide 2: Google AdMob Banner Ad (Automated)\n• Slide 3: Admin Banner #2 (Custom Picture / Title)\n• Slide 4: Google AdMob Banner Ad (Automated)",
                                    fontSize = 11.sp,
                                    color = Color(0xFF475569),
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    // 2. Banner Form (When adding/editing)
                    if (isCreatingNew || editingBanner != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFFF8FAFC),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = if (isCreatingNew) "➕ Add New Carousel Picture" else "✏️ Edit Picture Banner",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AceGreenDark
                                    )

                                    Text(
                                        text = "📐 Ideal Banner Size: 1200×600 px or 1080×540 px (2:1 Ratio). All image ratios auto-stretch without cropping!",
                                        fontSize = 11.sp,
                                        color = Color(0xFF0F4739),
                                        fontWeight = FontWeight.Medium
                                    )

                                    OutlinedTextField(
                                        value = inputTitle,
                                        onValueChange = { inputTitle = it },
                                        label = { Text("Banner Title", fontSize = 12.sp) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp)
                                    )

                                    OutlinedTextField(
                                        value = inputSubtitle,
                                        onValueChange = { inputSubtitle = it },
                                        label = { Text("Subtitle / Details", fontSize = 12.sp) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp)
                                    )

                                    OutlinedTextField(
                                        value = inputImageUrl,
                                        onValueChange = { inputImageUrl = it },
                                        label = { Text("Picture URL (http://...)", fontSize = 12.sp) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp)
                                    )

                                    // Image Presets
                                    Text("Or choose a preset picture:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF64748B))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        presetImages.forEach { (url, label) ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (inputImageUrl == url) Color(0xFFDCFCE7) else Color.White,
                                                border = androidx.compose.foundation.BorderStroke(1.dp, if (inputImageUrl == url) AceGreen else Color(0xFFE2E8F0)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { inputImageUrl = url }
                                            ) {
                                                Text(
                                                    text = label,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (inputImageUrl == url) AceGreenDark else Color(0xFF475569),
                                                    modifier = Modifier.padding(4.dp),
                                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                    maxLines = 2
                                                )
                                            }
                                        }
                                    }

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = inputBadge,
                                            onValueChange = { inputBadge = it },
                                            label = { Text("Badge Text", fontSize = 11.sp) },
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp)
                                        )

                                        OutlinedTextField(
                                            value = inputAction,
                                            onValueChange = { inputAction = it },
                                            label = { Text("Action (mock_tests/courses)", fontSize = 11.sp) },
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                    }

                                    // Slot Assignment
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Assign to:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        FilterChip(
                                            selected = targetSlot == 1,
                                            onClick = { targetSlot = 1 },
                                            label = { Text("Slot 1 (Slide 1)", fontSize = 10.sp) }
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        FilterChip(
                                            selected = targetSlot == 3,
                                            onClick = { targetSlot = 3 },
                                            label = { Text("Slot 3 (Slide 3)", fontSize = 10.sp) }
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = {
                                            isCreatingNew = false
                                            editingBanner = null
                                        }) {
                                            Text("Cancel", color = Color(0xFF64748B))
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Button(
                                            onClick = {
                                                val id = editingBanner?.id ?: "banner_${System.currentTimeMillis()}"
                                                val newBanner = AdBanner(
                                                    id = id,
                                                    title = inputTitle.ifBlank { "Special Announcement" },
                                                    subtitle = inputSubtitle.ifBlank { "Click to explore now" },
                                                    imageUrl = inputImageUrl.takeIf { it.isNotBlank() },
                                                    badgeText = inputBadge.ifBlank { "FEATURED" },
                                                    actionUrl = inputAction.ifBlank { "mock_tests" }
                                                )
                                                val slotIndex = if (targetSlot == 1) 0 else 1
                                                repository.updateAdBannerSlot(slotIndex, newBanner)
                                                Toast.makeText(context, "Banner saved to Slot $targetSlot!", Toast.LENGTH_SHORT).show()
                                                isCreatingNew = false
                                                editingBanner = null
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = AceGreenDark),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Save & Apply", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            Button(
                                onClick = {
                                    inputTitle = "All India Grand Test 2026"
                                    inputSubtitle = "Free Live Mock Test for All Aspirants"
                                    inputImageUrl = presetImages.first().first
                                    inputBadge = "LIVE NOW"
                                    inputAction = "mock_tests"
                                    targetSlot = 1
                                    isCreatingNew = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = AceGreenDark),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add / Upload New Picture Banner", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 3. Current Live Banners List
                    item {
                        Text(
                            text = "Live Active Banners (${adBanners.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark
                        )
                    }

                    items(adBanners, key = { "${it.id}_${it.title}" }) { banner ->
                        val slotIndex = adBanners.indexOf(banner)
                        val slotName = if (slotIndex == 0) "Slot 1 (Slide 1)" else if (slotIndex == 1) "Slot 3 (Slide 3)" else "Custom Extra"

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!banner.imageUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = banner.imageUrl,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(banner.bgGradientStart)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("🎨", fontSize = 18.sp)
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Color(0xFFEDE9FE)
                                        ) {
                                            Text(
                                                text = slotName,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF6B21A8),
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                        Text(
                                            text = banner.title,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AceTextDark,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = banner.subtitle,
                                            fontSize = 10.sp,
                                            color = Color(0xFF64748B),
                                            maxLines = 1
                                        )
                                    }
                                }

                                Row {
                                    IconButton(
                                        onClick = {
                                            editingBanner = banner
                                            inputTitle = banner.title
                                            inputSubtitle = banner.subtitle
                                            inputImageUrl = banner.imageUrl ?: ""
                                            inputBadge = banner.badgeText
                                            inputAction = banner.actionUrl
                                            targetSlot = if (slotIndex == 0) 1 else 3
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF2563EB), modifier = Modifier.size(18.dp))
                                    }

                                    if (adBanners.size > 2) {
                                        IconButton(
                                            onClick = {
                                                repository.deleteAdBanner(banner.id)
                                                Toast.makeText(context, "Banner deleted", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }


                }
            }
        }
    }
}

@Composable
private fun SupportCategoryOptionCard(
    title: String,
    subtitle: String,
    buttonLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFFE2E8F0)),
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFECFDF5)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(26.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = MinecraftFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        lineHeight = 16.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            com.example.ui.components.Tactile3DButton(
                text = buttonLabel,
                onClick = onClick,
                baseColor = AceGreen,
                shadowColor = AceGreenDark,
                height = 42.dp,
                shapeRadius = 14.dp,
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Native Share Sheet helper for "Share this App" inside the Three-Lines Drawer
 */
fun shareAppIntent(context: Context) {
    try {
        val shareText = buildString {
            appendLine("🚀 Prepare for SSC, UPSC, Railway, Banking & State Exams with AceYourExam!")
            appendLine("✓ Live Full-Length Mock Tests & PYQs")
            appendLine("✓ Instant Score & Solution Analysis")
            appendLine("✓ Subject-wise Study Matrix & Focus Streak")
            append("Join now on AceYourExam!")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "AceYourExam - Exam Preparation App")
            putExtra(Intent.EXTRA_TEXT, shareText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share AceYourExam with Friends"))
    } catch (e: Exception) {
        Toast.makeText(context, "Sharing AceYourExam link!", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Interactive Lesson Reminders Dialog (opened from Three-Lines Drawer -> "Lesson reminders")
 */
@Composable
fun LessonReminderDialog(
    repository: AppRepository,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currentActive by repository.reminderActive.collectAsState()
    val currentHour by repository.reminderHour.collectAsState()
    val currentMinute by repository.reminderMinute.collectAsState()

    var isEnabled by remember { mutableStateOf(currentActive) }
    var selectedHour by remember { mutableIntStateOf(currentHour) }
    var selectedMinute by remember { mutableIntStateOf(currentMinute) }

    val presetTimes = listOf(
        Triple("06:00 AM", 6, 0),
        Triple("09:00 AM", 9, 0),
        Triple("04:00 PM", 16, 0),
        Triple("06:00 PM", 18, 0),
        Triple("08:00 PM", 20, 0),
        Triple("10:00 PM", 22, 0)
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Lesson Reminders",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark
                        )
                        Text(
                            text = "Daily study & mock test alarm",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { isEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AceGreen
                        )
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Current Time Display with +/- Controls
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF0FDF4),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFFBBF7D0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                selectedHour = (selectedHour + 23) % 24
                                isEnabled = true
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Previous Hour", tint = AceGreenDark)
                        }

                        val amPm = if (selectedHour >= 12) "PM" else "AM"
                        val displayHour = when {
                            selectedHour == 0 -> 12
                            selectedHour > 12 -> selectedHour - 12
                            else -> selectedHour
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "%02d:%02d %s".format(displayHour, selectedMinute, amPm),
                                fontFamily = MinecraftFontFamily,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceGreenDark
                            )
                            Text(
                                text = if (isEnabled) "Reminder Active Daily" else "Reminder Paused",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isEnabled) Color(0xFF15803D) else Color(0xFF94A3B8)
                            )
                        }

                        IconButton(
                            onClick = {
                                selectedHour = (selectedHour + 1) % 24
                                isEnabled = true
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Next Hour", tint = AceGreenDark)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Quick Schedule Presets",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF475569)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 2 rows of 3 preset chips
                for (row in 0 until 2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (col in 0 until 3) {
                            val idx = row * 3 + col
                            val (label, h, m) = presetTimes[idx]
                            val isSelected = selectedHour == h && selectedMinute == m && isEnabled
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) AceGreen else Color(0xFFF8FAFC),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isSelected) AceGreenDark else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        selectedHour = h
                                        selectedMinute = m
                                        isEnabled = true
                                    }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else AceTextDark,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                    }
                    Button(
                        onClick = {
                            repository.setReminderTime(selectedHour, selectedMinute, isEnabled)
                            Toast.makeText(
                                context,
                                if (isEnabled) "Daily study reminder saved!" else "Lesson reminders turned off",
                                Toast.LENGTH_SHORT
                            ).show()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

/**
 * Interactive 5-Star Rate the App Dialog (opened from Three-Lines Drawer -> "Rate the app")
 */
@Composable
fun RateAppDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedStars by remember { mutableIntStateOf(5) }
    var reviewComment by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                com.example.ui.components.Star3DEmoji(modifier = Modifier.size(54.dp))

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Enjoying AceYourExam?",
                    fontFamily = MinecraftFontFamily,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Tap a star to rate your exam preparation experience!",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (star in 1..5) {
                        val isFilled = star <= selectedStars
                        IconButton(
                            onClick = { selectedStars = star },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = if (isFilled) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "$star Stars",
                                tint = if (isFilled) Color(0xFFF59E0B) else Color(0xFFCBD5E1),
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = reviewComment,
                    onValueChange = { reviewComment = it },
                    placeholder = { Text("Tell us what you love or what we should add next...", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    minLines = 2,
                    maxLines = 3
                )

                Spacer(modifier = Modifier.height(18.dp))

                com.example.ui.components.Tactile3DButton(
                    text = "Submit $selectedStars-Star Rating",
                    onClick = {
                        Toast.makeText(
                            context,
                            "Thank you for your $selectedStars-star rating! ⭐",
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismiss()
                    },
                    baseColor = AceGreen,
                    shadowColor = AceGreenDark,
                    height = 46.dp,
                    shapeRadius = 14.dp,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(onClick = onDismiss) {
                    Text("Maybe Later", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                }
            }
        }
    }
}

/**
 * Interactive Share Feedback Dialog (opened from Three-Lines Drawer -> "Share feedback")
 */
@Composable
fun ShareFeedbackDialog(
    initialCategory: String = "Suggestion",
    repository: AppRepository? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val categories = listOf("Suggestion", "New Exam Request", "Technical Issue", "Academic Content", "Account & Sync")
    var selectedCategory by remember { mutableStateOf(initialCategory) }
    var feedbackText by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Share Feedback",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark
                        )
                        Text(
                            text = "Help us make AceYourExam even better",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Category chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        val isSelected = selectedCategory == cat
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) AceGreen else Color(0xFFF1F5F9),
                            modifier = Modifier.clickable { selectedCategory = cat }
                        ) {
                            Text(
                                text = cat,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else AceTextDark,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = feedbackText,
                    onValueChange = { feedbackText = it },
                    placeholder = { Text("Write your feedback, exam request, or issue details here...", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    minLines = 3,
                    maxLines = 5
                )

                Spacer(modifier = Modifier.height(16.dp))

                com.example.ui.components.Tactile3DButton(
                    text = "Submit Feedback",
                    onClick = {
                        if (feedbackText.isBlank()) {
                            Toast.makeText(context, "Please write a short feedback message first", Toast.LENGTH_SHORT).show()
                        } else {
                            try {
                                repository?.db?.collection("user_feedback")?.add(
                                    mapOf(
                                        "category" to selectedCategory,
                                        "message" to feedbackText.trim(),
                                        "userId" to (repository.getEffectiveUserId()),
                                        "userName" to repository.userName.value,
                                        "timestamp" to System.currentTimeMillis()
                                    )
                                )
                            } catch (_: Exception) {}
                            Toast.makeText(context, "Feedback submitted! Thank you!", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    },
                    baseColor = AceGreen,
                    shadowColor = AceGreenDark,
                    height = 44.dp,
                    shapeRadius = 12.dp,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        sendFeedbackEmail(context, "AceYourExam Feedback [$selectedCategory]")
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, tint = AceGreenDark, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send via Email (xsupreme@gmail.com)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AceGreenDark)
                }
            }
        }
    }
}

/**
 * Interactive Notification Settings Dialog (opened from Three-Lines Drawer -> "Notifications")
 */
@Composable
fun NotificationSettingsDialog(
    repository: AppRepository,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ace_your_exam_prefs", Context.MODE_PRIVATE) }
    var studyAlerts by remember { mutableStateOf(prefs.getBoolean("notif_study_alerts", true)) }
    var newTestsAlerts by remember { mutableStateOf(prefs.getBoolean("notif_new_tests", true)) }
    var examNoticeAlerts by remember { mutableStateOf(prefs.getBoolean("notif_exam_notices", true)) }
    var streakProtectionAlerts by remember { mutableStateOf(prefs.getBoolean("notif_streak_alerts", true)) }
    val chatNotifsEnabled by repository.chatNotificationsEnabled.collectAsState()
    val chatSoundEnabled by repository.chatSoundVibrationEnabled.collectAsState()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Notification Settings",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark
                        )
                        Text(
                            text = "Manage alerts for chats, tests, streaks & notices",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                NotificationToggleRow(
                    title = "Chat Message Alerts",
                    subtitle = "Receive notifications for new friend messages & requests",
                    checked = chatNotifsEnabled,
                    onCheckedChange = {
                        repository.setChatNotificationsEnabled(it)
                    }
                )

                NotificationToggleRow(
                    title = "Chat Sound & Vibration",
                    subtitle = "Play alert sound and vibrate on incoming messages",
                    checked = chatSoundEnabled,
                    onCheckedChange = {
                        repository.setChatSoundVibrationEnabled(it)
                    }
                )

                NotificationToggleRow(
                    title = "Daily Study Reminders",
                    subtitle = "Timely alerts for your scheduled study sessions",
                    checked = studyAlerts,
                    onCheckedChange = {
                        studyAlerts = it
                        prefs.edit().putBoolean("notif_study_alerts", it).apply()
                        repository.toggleReminder(it)
                        com.example.notifications.SmartNotificationScheduler.scheduleAll(context)
                    }
                )

                NotificationToggleRow(
                    title = "New Mock Test Uploads",
                    subtitle = "Instant alert when new tests are added to Cloud",
                    checked = newTestsAlerts,
                    onCheckedChange = {
                        newTestsAlerts = it
                        prefs.edit().putBoolean("notif_new_tests", it).apply()
                    }
                )

                NotificationToggleRow(
                    title = "Official Notice Board Alerts",
                    subtitle = "Admit cards, exam dates & commission releases",
                    checked = examNoticeAlerts,
                    onCheckedChange = {
                        examNoticeAlerts = it
                        prefs.edit().putBoolean("notif_exam_notices", it).apply()
                    }
                )

                NotificationToggleRow(
                    title = "Streak Protection Alerts",
                    subtitle = "Remind before midnight so you never lose your streak",
                    checked = streakProtectionAlerts,
                    onCheckedChange = {
                        streakProtectionAlerts = it
                        prefs.edit().putBoolean("notif_streak_alerts", it).apply()
                        com.example.notifications.SmartNotificationScheduler.scheduleAll(context)
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                com.example.ui.components.Tactile3DButton(
                    text = "Done & Save Preferences",
                    onClick = {
                        com.example.notifications.SmartNotificationScheduler.scheduleAll(context)
                        com.example.util.NotificationHelper.sendCustomDinoNotification(
                            context = context,
                            voice = com.example.notifications.DinoVoice.RAZZ,
                            badgeText = "Alerts Active",
                            title = "Dino Notifications Active!",
                            message = "Daily smart reminders & streak alerts are set at the right times.",
                            footerHint = "⚡ Random daily tips from Razz, Champ, Hammu & Ladki",
                            ctaLabel = "OPEN ➔"
                        )
                        onDismiss()
                    },
                    baseColor = AceGreen,
                    shadowColor = AceGreenDark,
                    height = 44.dp,
                    shapeRadius = 12.dp,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = AceTextDark)
            Text(text = subtitle, fontSize = 11.sp, color = Color(0xFF64748B))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AceGreen
            )
        )
    }
}

/**
 * Terms of Use & Privacy Policy In-App Reader Dialog (opened from Three-Lines Drawer footer)
 */
@Composable
fun LegalDocumentDialog(
    isPrivacyPolicy: Boolean,
    onDismiss: () -> Unit
) {
    val title = if (isPrivacyPolicy) "Privacy Policy" else "Terms of Use"
    val bodyText = if (isPrivacyPolicy) {
        """
        1. Information We Collect
        AceYourExam stores your study progress, mock test attempts, accuracy statistics, and daily study streak so you can seamlessly resume your preparation across sessions.

        2. Cloud Synchronization
        When you sign in with Google or a student handle, your profile, test scores, and folder progress are securely synchronized via Google Firebase Firestore.

        3. Data Protection & Security
        We do not sell your personal contact data to third parties. All communication with our backend uses encrypted HTTPS connections.

        4. Manage or Delete Your Data
        You can update your profile name, handle, target exam, or sign out at any time from the Three-Lines menu or Profile tab. For account deletion inquiries, email xsupreme@gmail.com.
        """.trimIndent()
    } else {
        """
        1. Educational Purpose
        AceYourExam provides mock tests, previous year question papers (PYQs), short practice sets, and study notes to help students prepare for competitive, school, university, and skill examinations.

        2. Fair Use & Academic Integrity
        All question banks, explanations, and study notes are provided for personal exam preparation. Automated scraping or unauthorized redistribution of test papers is prohibited.

        3. Test Scoring & Rankings
        Scores are calculated automatically based on each exam's positive and negative marking scheme. All India Leaderboard rankings reflect verified test attempts and study streaks.

        4. Support & Contact
        For any questions regarding these Terms of Use, please reach out to our Student Support Desk via Help & Support or email xsupreme@gmail.com.
        """.trimIndent()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        fontFamily = MinecraftFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color(0xFFE2E8F0))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = bodyText,
                        fontSize = 13.sp,
                        color = Color(0xFF334155),
                        lineHeight = 19.sp
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                val onlineDocUrl = if (isPrivacyPolicy) {
                    "https://hammu605.github.io/AceYourExam-Web/privacy-policy.html"
                } else {
                    "https://hammu605.github.io/AceYourExam-Web/terms.html"
                }
                val ctx = androidx.compose.ui.platform.LocalContext.current
                OutlinedButton(
                    onClick = {
                        try {
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(onlineDocUrl)).apply {
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            ctx.startActivity(intent)
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, AceGreenDark)
                ) {
                    Text(
                        text = if (isPrivacyPolicy) "View Privacy Policy Online" else "View Terms of Use Online",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceGreenDark
                    )
                }

                com.example.ui.components.Tactile3DButton(
                    text = "Close",
                    onClick = onDismiss,
                    baseColor = AceGreen,
                    shadowColor = AceGreenDark,
                    height = 42.dp,
                    shapeRadius = 12.dp,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

