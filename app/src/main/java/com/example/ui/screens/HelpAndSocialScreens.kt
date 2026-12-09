package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppRepository
import com.example.ui.theme.MinecraftFontFamily
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Help Center Screen matching attachment 3 (3_20261027_133156_0002.png).
 * Tapping any of the 3 issue cards sends a direct pre-written email to xsupream@gmail.com
 * with the sender's app username and email based on the selected topic.
 */
@Composable
fun HelpCenterScreen(
    repository: AppRepository? = null,
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val context = LocalContext.current

    val userNameFlow = remember(repository) { repository?.userName ?: MutableStateFlow("Student") }
    val userHandleFlow = remember(repository) { repository?.userHandle ?: MutableStateFlow("@student_aye") }
    val userName by userNameFlow.collectAsState()
    val userHandle by userHandleFlow.collectAsState()
    val currentUser by com.example.util.GoogleAuthHelper.currentUserState.collectAsState()
    val signedInEmail by com.example.util.GoogleAuthHelper.signedInEmailState.collectAsState()
    val activeEmail = currentUser?.email ?: signedInEmail ?: ""

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF3F4F6))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Back Button at Top-Left
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBackIos,
                    contentDescription = "Back",
                    tint = Color(0xFF141414),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Heading: "help and support" in Pixel Font
        Text(
            text = "help and support",
            fontFamily = MinecraftFontFamily,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF141414),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp)
        )

        // Hero Dino Support Banner ("hello, how can I assist you?")
        Image(
            painter = painterResource(R.drawable.bg_help_hero_dino),
            contentDescription = "hello, how can I assist you?",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
        )

        Spacer(modifier = Modifier.height(22.dp))

        // 3 Issue Category Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            com.example.ui.components.StaggeredEntrance(
                index = 0,
                style = com.example.ui.components.EntranceStyle.GLIDE_GENTLE,
                modifier = Modifier.weight(1f)
            ) {
                HelpIssueOptionCard(
                    iconRes = R.drawable.ic_help_technical,
                    title = "technical /\nmaterial issue",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        sendSupportTopicEmail(
                            context = context,
                            topicType = "technical",
                            userName = userName,
                            userHandle = userHandle,
                            userEmail = activeEmail
                        )
                    }
                )
            }

            com.example.ui.components.StaggeredEntrance(
                index = 1,
                style = com.example.ui.components.EntranceStyle.GLIDE_GENTLE,
                modifier = Modifier.weight(1f)
            ) {
                HelpIssueOptionCard(
                    iconRes = R.drawable.ic_help_passkey,
                    title = "passkey\nrecovery",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        sendSupportTopicEmail(
                            context = context,
                            topicType = "passkey",
                            userName = userName,
                            userHandle = userHandle,
                            userEmail = activeEmail
                        )
                    }
                )
            }

            com.example.ui.components.StaggeredEntrance(
                index = 2,
                style = com.example.ui.components.EntranceStyle.GLIDE_GENTLE,
                modifier = Modifier.weight(1f)
            ) {
                HelpIssueOptionCard(
                    iconRes = R.drawable.ic_help_idea,
                    title = "Have an\nidea ?",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        sendSupportTopicEmail(
                            context = context,
                            topicType = "idea",
                            userName = userName,
                            userHandle = userHandle,
                            userEmail = activeEmail
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun HelpIssueOptionCard(
    iconRes: Int,
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(178.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFFAFBFD),
        border = androidx.compose.foundation.BorderStroke(1.8.dp, Color(0xFFD5DCE6)),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = title,
                modifier = Modifier.size(58.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = title,
                fontFamily = MinecraftFontFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
        }
    }
}

/**
 * Social Media ("Follow us") Screen matching attachment 2 (2_20261027_133156_0001.png).
 * Dynamically loads Website, YouTube, Instagram, and Facebook URLs from Firebase Firestore.
 */
@Composable
fun SocialMediaScreen(
    onBack: () -> Unit,
    onContactSupport: () -> Unit = {}
) {
    androidx.activity.compose.BackHandler { onBack() }
    val context = LocalContext.current

    var websiteUrl by remember { mutableStateOf("https://aceyourexam.com") }
    var youtubeUrl by remember { mutableStateOf("https://youtube.com") }
    var instagramUrl by remember { mutableStateOf("https://instagram.com") }
    var facebookUrl by remember { mutableStateOf("https://facebook.com") }

    // Real-time Firebase Firestore listener for social media links
    DisposableEffect(Unit) {
        if (com.example.data.LocalModeConfig.OFFLINE_CATALOG_ONLY) {
            return@DisposableEffect onDispose { }
        }
        val db = try { FirebaseFirestore.getInstance() } catch (_: Exception) { null }

        fun applyMap(data: Map<String, Any>?) {
            if (data == null) return
            for ((rawKey, rawVal) in data) {
                val key = rawKey.trim().lowercase()
                val value = (rawVal as? String)?.trim().orEmpty()
                if (value.isBlank()) continue
                when {
                    key.contains("web") || key == "site" -> websiteUrl = value
                    key.contains("youtube") || key == "yt" -> youtubeUrl = value
                    key.contains("insta") || key == "ig" -> instagramUrl = value
                    key.contains("face") || key == "fb" -> facebookUrl = value
                }
            }
        }

        // Seed default document in social_media/links if it doesn't exist so admin can edit in console
        db?.collection("social_media")?.document("links")?.get()
            ?.addOnSuccessListener { snap ->
                if (snap != null && snap.exists()) {
                    applyMap(snap.data)
                } else {
                    val defaults = mapOf(
                        "website" to websiteUrl,
                        "youtube" to youtubeUrl,
                        "instagram" to instagramUrl,
                        "facebook" to facebookUrl
                    )
                    db.collection("social_media").document("links").set(defaults)
                }
            }

        val reg1 = db?.collection("social_media")?.addSnapshotListener { snap, _ ->
            if (snap != null) {
                for (doc in snap.documents) {
                    applyMap(doc.data)
                    val platform = (doc.getString("platform") ?: doc.getString("name") ?: doc.getString("title") ?: doc.id)
                        .trim().lowercase()
                    val link = (doc.getString("url") ?: doc.getString("link") ?: "").trim()
                    if (link.isNotBlank()) {
                        when {
                            platform.contains("web") -> websiteUrl = link
                            platform.contains("youtube") || platform == "yt" -> youtubeUrl = link
                            platform.contains("insta") || platform == "ig" -> instagramUrl = link
                            platform.contains("face") || platform == "fb" -> facebookUrl = link
                        }
                    }
                }
            }
        }

        val reg2 = db?.collection("app_config")?.document("social_links")
            ?.addSnapshotListener { snap, _ ->
                if (snap != null && snap.exists()) {
                    applyMap(snap.data)
                }
            }

        onDispose {
            reg1?.remove()
            reg2?.remove()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        // Top soft mint-green to white vertical gradient matching screenshot
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFD9F2E1),
                            Color(0xFFEAF7EE),
                            Color.White
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top-Left Back Button "<"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBackIos,
                        contentDescription = "Back",
                        tint = Color(0xFF111827),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Pixel Title: "Follow us"
            Text(
                text = "Follow us",
                fontFamily = MinecraftFontFamily,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0A0A0A),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Subtitle
            Text(
                text = "Join the AceYourExam community and stay updated with what’s new.",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF111827),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // 1. Website
            com.example.ui.components.StaggeredEntrance(
                index = 0,
                style = com.example.ui.components.EntranceStyle.PODIUM_RISE
            ) {
                FollowUsGreenCard(
                    label = "Website",
                    brandType = "website",
                    onClick = { openWebUrl(context, websiteUrl) }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. YouTube
            com.example.ui.components.StaggeredEntrance(
                index = 1,
                style = com.example.ui.components.EntranceStyle.PODIUM_RISE
            ) {
                FollowUsGreenCard(
                    label = "YouTube",
                    brandType = "youtube",
                    onClick = { openWebUrl(context, youtubeUrl) }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Instagram
            com.example.ui.components.StaggeredEntrance(
                index = 2,
                style = com.example.ui.components.EntranceStyle.PODIUM_RISE
            ) {
                FollowUsGreenCard(
                    label = "Instagram",
                    brandType = "instagram",
                    onClick = { openWebUrl(context, instagramUrl) }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 4. Facebook
            com.example.ui.components.StaggeredEntrance(
                index = 3,
                style = com.example.ui.components.EntranceStyle.PODIUM_RISE
            ) {
                FollowUsGreenCard(
                    label = "Facebook",
                    brandType = "facebook",
                    onClick = { openWebUrl(context, facebookUrl) }
                )
            }

            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.height(48.dp))

            // Footer: "Need help? Contact support"
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = Color(0xFF0A0A0A),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    ) {
                        append("Need help? Contact ")
                    }
                    withStyle(
                        SpanStyle(
                            color = Color(0xFF4FA362),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            textDecoration = TextDecoration.Underline
                        )
                    ) {
                        append("support")
                    }
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onContactSupport() }
                    .padding(vertical = 8.dp, horizontal = 12.dp),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun FollowUsGreenCard(
    label: String,
    brandType: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF2E723E))
            .clickable { onClick() }
            .padding(start = 3.dp, top = 3.dp, end = 3.dp, bottom = 5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(15.dp))
                .background(Color(0xFF4FA362))
                .border(1.dp, Color(0xFF63B475), RoundedCornerShape(15.dp))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Circular light-green icon badge
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF8CC699)),
                    contentAlignment = Alignment.Center
                ) {
                    FollowUsPlatformIcon(
                        brandType = brandType,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.width(18.dp))

                Text(
                    text = label,
                    fontFamily = MinecraftFontFamily,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF090D0A)
                )
            }

            // Pixel-style right chevron ">"
            PixelRightChevron(
                color = Color(0xFF286636),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun FollowUsPlatformIcon(
    brandType: String,
    modifier: Modifier = Modifier
) {
    val iconColor = Color(0xFF286636)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)

        when (brandType) {
            "website" -> {
                // Globe with meridian & equator lines
                val r = w * 0.42f
                val center = Offset(w * 0.5f, h * 0.5f)
                drawCircle(color = iconColor, radius = r, center = center, style = stroke)
                drawOval(
                    color = iconColor,
                    topLeft = Offset(w * 0.30f, h * 0.08f),
                    size = Size(w * 0.40f, h * 0.84f),
                    style = stroke
                )
                drawLine(
                    color = iconColor,
                    start = Offset(w * 0.10f, h * 0.38f),
                    end = Offset(w * 0.90f, h * 0.38f),
                    strokeWidth = w * 0.08f
                )
                drawLine(
                    color = iconColor,
                    start = Offset(w * 0.10f, h * 0.62f),
                    end = Offset(w * 0.90f, h * 0.62f),
                    strokeWidth = w * 0.08f
                )
            }
            "youtube" -> {
                // Rounded rectangle play badge + light green play triangle
                drawRoundRect(
                    color = iconColor,
                    topLeft = Offset(w * 0.08f, h * 0.20f),
                    size = Size(w * 0.84f, h * 0.60f),
                    cornerRadius = CornerRadius(w * 0.18f, w * 0.18f)
                )
                val triangle = Path().apply {
                    moveTo(w * 0.41f, h * 0.35f)
                    lineTo(w * 0.64f, h * 0.50f)
                    lineTo(w * 0.41f, h * 0.65f)
                    close()
                }
                drawPath(triangle, color = Color(0xFF8CC699))
            }
            "instagram" -> {
                // Rounded square camera outline + lens circle + top-right dot
                drawRoundRect(
                    color = iconColor,
                    topLeft = Offset(w * 0.12f, h * 0.12f),
                    size = Size(w * 0.76f, h * 0.76f),
                    cornerRadius = CornerRadius(w * 0.22f, w * 0.22f),
                    style = stroke
                )
                drawCircle(
                    color = iconColor,
                    radius = w * 0.18f,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = stroke
                )
                drawCircle(
                    color = iconColor,
                    radius = w * 0.05f,
                    center = Offset(w * 0.70f, h * 0.30f)
                )
            }
            "facebook" -> {
                // Bold "f" letterform
                val fStroke = w * 0.14f
                drawLine(
                    color = iconColor,
                    start = Offset(w * 0.52f, h * 0.22f),
                    end = Offset(w * 0.52f, h * 0.84f),
                    strokeWidth = fStroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = iconColor,
                    start = Offset(w * 0.52f, h * 0.22f),
                    end = Offset(w * 0.68f, h * 0.22f),
                    strokeWidth = fStroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = iconColor,
                    start = Offset(w * 0.36f, h * 0.50f),
                    end = Offset(w * 0.66f, h * 0.50f),
                    strokeWidth = fStroke,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun PixelRightChevron(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val step = size.width / 5f
        for (i in 0..2) {
            drawRect(
                color = color,
                topLeft = Offset(step * (i + 1), step * i),
                size = Size(step, step)
            )
            drawRect(
                color = color,
                topLeft = Offset(step * (3 - i), step * (i + 2)),
                size = Size(step, step)
            )
        }
    }
}
