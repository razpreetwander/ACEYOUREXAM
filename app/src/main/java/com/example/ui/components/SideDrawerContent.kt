package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.MinecraftFontFamily

@Composable
fun SideDrawerContent(
    reminderActive: Boolean,
    reminderHour: Int = 20,
    reminderMinute: Int = 0,
    onToggleReminder: (Boolean) -> Unit,
    onNavigate: (String) -> Unit,
    onClose: () -> Unit,
    repository: com.example.data.AppRepository? = null
) {
    val context = LocalContext.current
    val currentUser by com.example.util.GoogleAuthHelper.currentUserState.collectAsState()
    val signedInEmail by com.example.util.GoogleAuthHelper.signedInEmailState.collectAsState()
    val isGoogleSigningIn by com.example.util.GoogleAuthHelper.isSigningIn.collectAsState()
    val isGuestMode = repository?.isGuestMode?.collectAsState()?.value ?: false
    val userName = repository?.userName?.collectAsState()?.value ?: ""
    val userHandle = repository?.userHandle?.collectAsState()?.value ?: ""
    val userDigit = repository?.userDigit?.collectAsState()?.value ?: 1L
    val activeEmail = currentUser?.email ?: signedInEmail
    val activeAccountLabel = when {
        !activeEmail.isNullOrBlank() -> activeEmail
        !isGuestMode && userHandle.isNotBlank() -> "$userName ($userHandle • #$userDigit)"
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(310.dp)
            .background(Color(0xFFF7F2FA))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp)
    ) {
        // Top Header: Centered Pixel "AceYourExam" Title
        Text(
            text = "AceYourExam",
            fontFamily = MinecraftFontFamily,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF6B7280),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 12.dp)
        )

        // Thin Dark Divider
        HorizontalDivider(
            color = Color(0xFF4B5563),
            thickness = 1.dp,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // 1. My courses
        DrawerMenuRow(
            iconRes = R.drawable.ic_drawer_courses,
            title = "My courses",
            onClick = { onNavigate("courses") }
        )

        // 2. Lesson reminders (with Minecraft torch and On/Off state)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { onNavigate("lesson_reminders") }
                .padding(vertical = 9.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_drawer_reminder_bell),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "Lesson reminders",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1E293B)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { onToggleReminder(!reminderActive) }
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_drawer_torch),
                    contentDescription = "Torch indicator",
                    modifier = Modifier.size(width = 12.dp, height = 24.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (reminderActive) "On" else "Off",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF475569)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = Color(0xFF334155)
                )
            }
        }

        // 3. Homescreen widget
        DrawerMenuRow(
            iconRes = R.drawable.ic_drawer_widget,
            title = "Homescreen widget",
            onClick = { onNavigate("widgets") }
        )

        // 4. Share feedback
        DrawerMenuRow(
            iconRes = R.drawable.ic_drawer_feedback,
            title = "Share feedback",
            onClick = { onNavigate("feedback") }
        )

        // 5. Rate the app
        DrawerMenuRow(
            iconRes = R.drawable.ic_drawer_rate,
            title = "Rate the app",
            onClick = { onNavigate("rate") }
        )

        // 6. FAQs
        DrawerMenuRow(
            iconRes = R.drawable.ic_drawer_faq,
            title = "FAQs",
            onClick = { onNavigate("faqs") }
        )

        // 7. Help center
        DrawerMenuRow(
            iconRes = R.drawable.ic_drawer_help,
            title = "Help center",
            onClick = { onNavigate("support") }
        )

        // 8. Social media
        DrawerMenuRow(
            iconRes = R.drawable.ic_drawer_social,
            title = "Social media",
            onClick = { onNavigate("follow_us") }
        )

        // Thin Dark Divider
        HorizontalDivider(
            color = Color(0xFF4B5563),
            thickness = 1.dp,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        // Section Header: "Settings"
        Text(
            text = "Settings",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1E293B),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
        )

        // Notifications
        DrawerMenuRow(
            iconRes = R.drawable.ic_drawer_notification,
            title = "Notifications",
            onClick = { onNavigate("notifications") }
        )

        // Share this App
        DrawerMenuRow(
            iconRes = R.drawable.ic_drawer_share,
            title = "Share this App",
            onClick = { onNavigate("share") }
        )

        Spacer(modifier = Modifier.height(26.dp))

        // Circular Stamp
        Image(
            painter = painterResource(R.drawable.ic_drawer_stamp),
            contentDescription = "AceYourExam Stamp",
            modifier = Modifier
                .size(76.dp)
                .align(Alignment.CenterHorizontally)
        )

        Spacer(modifier = Modifier.height(8.dp))

        // App Version
        Text(
            text = "App version 3.0.24 (126)",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1E293B),
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Terms of use & Privacy policy Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { onNavigate("terms") },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Terms of use",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Button(
                onClick = { onNavigate("privacy") },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Privacy policy",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // Discrete Account / Log Out status at the bottom
        Spacer(modifier = Modifier.height(14.dp))
        if (!activeAccountLabel.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFEDE9FE).copy(alpha = 0.5f))
                    .clickable {
                        com.example.util.GoogleAuthHelper.signOut(context, repository) {
                            onNavigate("login")
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = activeAccountLabel,
                    fontSize = 11.sp,
                    color = Color(0xFF475569),
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        com.example.util.GoogleAuthHelper.signOut(context, repository) {
                            onNavigate("login")
                        }
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        Icons.Default.Logout,
                        contentDescription = "Log Out",
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        onNavigate("login")
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isGoogleSigningIn) "Signing in..." else "Go to Login Page",
                    fontSize = 11.sp,
                    color = Color(0xFF6B7280),
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun DrawerMenuRow(
    iconRes: Int,
    title: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 9.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF1E293B)
            )
        }

        Icon(
            Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = Color(0xFF334155)
        )
    }
}
