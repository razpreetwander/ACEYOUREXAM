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
    isCatalogReady: Boolean = false,
    onSplashFinished: () -> Unit
) {
    var targetProgress by remember { mutableFloatStateOf(0.08f) }
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "splash_progress"
    )
    val latestCatalogReady by rememberUpdatedState(isCatalogReady)
    var hasFinished by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val startMs = System.currentTimeMillis()
        val minSplashMs = 350L
        val maxWaitMs = 900L

        // Smoothly fill the green progress line while metadata & cache sync in background
        while (true) {
            val elapsed = System.currentTimeMillis() - startMs
            val ready = latestCatalogReady
            if (ready && elapsed >= minSplashMs) {
                break
            }
            if (elapsed >= maxWaitMs) {
                break
            }
            val timeRatio = (elapsed.toFloat() / maxWaitMs.toFloat()).coerceIn(0f, 1f)
            targetProgress = (0.15f + (timeRatio * 0.75f)).coerceAtMost(0.92f)
            delay(30L)
        }

        targetProgress = 1f
        delay(80L)
        if (!hasFinished) {
            hasFinished = true
            onSplashFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        com.example.ui.components.ScreenEnterMotion(
            style = com.example.ui.components.EntranceStyle.ZOOM_POP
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
                    text = if (targetProgress >= 0.95f) "Ready!" else "Syncing live folders & tests...",
                    fontFamily = MinecraftFontFamily,
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }
        }
    }
}
