package com.example.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceTextDark
import com.example.ui.theme.MinecraftFontFamily
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit
) {
    var targetProgress by remember { mutableFloatStateOf(0.25f) }
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "splash_progress"
    )

    LaunchedEffect(Unit) {
        targetProgress = 1f
        delay(350L)
        onSplashFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .clickable { onSplashFinished() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            // Authentic Opening PDF Page 1 Mascot
            Image(
                painter = painterResource(id = R.drawable.ic_opening_splash_dino),
                contentDescription = "AceYourExam Splash Mascot",
                modifier = Modifier.size(210.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "AceYourExam",
                fontFamily = MinecraftFontFamily,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = AceTextDark
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Educational Revaluation",
                fontFamily = MinecraftFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = AceGreen
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Loading bar
            Box(
                modifier = Modifier
                    .width(200.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = AceGreen,
                    trackColor = Color(0xFFE2E8F0)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Loading desk...",
                fontFamily = MinecraftFontFamily,
                fontSize = 12.sp,
                color = Color(0xFF64748B)
            )
        }
    }
}
