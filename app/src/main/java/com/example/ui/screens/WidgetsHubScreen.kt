package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AppRepository
import com.example.ui.components.Tactile3DButton
import com.example.ui.theme.AceTextDark
import com.example.ui.theme.MinecraftFontFamily
import com.example.widget.DinoSquareStreakWidgetProvider
import com.example.widget.DinoWideStreakWidgetProvider
import com.example.widget.WidgetHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WidgetsHubScreen(
    repository: AppRepository,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userStreak by repository.userStreak.collectAsStateWithLifecycle()
    val userGoal by repository.userGoal.collectAsStateWithLifecycle()

    var isWideAdded by remember {
        mutableStateOf(WidgetHelper.isWidgetAdded(context, DinoWideStreakWidgetProvider::class.java))
    }
    var isSquareAdded by remember {
        mutableStateOf(WidgetHelper.isWidgetAdded(context, DinoSquareStreakWidgetProvider::class.java))
    }
    var showTroubleshootDialog by remember { mutableStateOf(false) }

    // Periodically refresh widget active status while on this screen
    LaunchedEffect(Unit) {
        while (true) {
            isWideAdded = WidgetHelper.isWidgetAdded(context, DinoWideStreakWidgetProvider::class.java)
            isSquareAdded = WidgetHelper.isWidgetAdded(context, DinoSquareStreakWidgetProvider::class.java)
            delay(1000)
        }
    }

    fun handlePinWidget(providerClass: Class<*>) {
        val countBefore = WidgetHelper.getWidgetCount(context, providerClass)
        val requested = WidgetHelper.pinWidget(context, providerClass)
        WidgetHelper.updateAllWidgets(context)
        if (!requested) {
            showTroubleshootDialog = true
            return
        }
        scope.launch {
            delay(1500)
            val countAfter = WidgetHelper.getWidgetCount(context, providerClass)
            isWideAdded = WidgetHelper.isWidgetAdded(context, DinoWideStreakWidgetProvider::class.java)
            isSquareAdded = WidgetHelper.isWidgetAdded(context, DinoSquareStreakWidgetProvider::class.java)
            if (countAfter > countBefore) {
                Toast.makeText(context, "Widget added to your Home Screen.", Toast.LENGTH_SHORT).show()
            } else if (countAfter == 0) {
                // If the launcher silently ignored requestPinAppWidget (common on Xiaomi/Vivo/Oppo/Realme),
                // show the 1-tap permission & manual setup helper dialog so the user is never stuck.
                showTroubleshootDialog = true
            }
        }
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top App Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = AceTextDark
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add Widgets",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                }

                IconButton(onClick = { showTroubleshootDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.HelpOutline,
                        contentDescription = "Widget Setup Help",
                        tint = Color(0xFF0F4739)
                    )
                }
            }
        }

        com.example.ui.components.ScreenEnterMotion(
            style = com.example.ui.components.EntranceStyle.ZOOM_POP
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Tap 'Add to Home Screen' to place Dino on your phone screen.",
                    fontSize = 13.sp,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

            // ==========================================
            // WIDGET 1: Rex Astronaut Streak (Wide 4x2)
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "1. Rex Astronaut Streak (Wide)",
                    fontFamily = MinecraftFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isWideAdded) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFDCFCE7),
                        border = BorderStroke(1.dp, Color(0xFF10B981))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Added",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF166534),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Live Preview Card (Orange)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp)
                    .shadow(6.dp, RoundedCornerShape(26.dp)),
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFFFF6500),
                border = ButtonDefaults.outlinedButtonBorder.copy(
                    brush = androidx.compose.ui.graphics.SolidColor(Color(0xFFFFA040)),
                    width = 2.dp
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFFFF7A00), Color(0xFFFF5500))
                            )
                        )
                        .padding(start = 18.dp, top = 14.dp, end = 12.dp, bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_widget_fire),
                                    contentDescription = "Flame",
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$userStreak Days",
                                    fontFamily = MinecraftFontFamily,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "It's a bird, it's a plane!\nIT'S REX!",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFF2D6),
                                lineHeight = 17.sp
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0x33FFFFFF)
                            ) {
                                Text(
                                    text = "$userGoal • Tap to study",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Image(
                            painter = painterResource(id = R.drawable.ic_widget_dino_astro),
                            contentDescription = "Astronaut Dino on Skateboard",
                            modifier = Modifier.size(130.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Tactile3DButton(
                text = if (isWideAdded) "Added • Add Another" else "Add to Home Screen",
                onClick = {
                    handlePinWidget(DinoWideStreakWidgetProvider::class.java)
                },
                modifier = Modifier.fillMaxWidth(),
                baseColor = Color(0xFF0F4739),
                shadowColor = Color(0xFF10392D),
                height = 50.dp,
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(28.dp))

            // ==========================================
            // WIDGET 2: Desert Fossil Streak (Square 2x2)
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "2. Desert Streak Widget (Square)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isSquareAdded) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFDCFCE7),
                        border = BorderStroke(1.dp, Color(0xFF10B981))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Added",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF166534),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Live Preview Card (Sky Blue & Desert)
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .size(175.dp)
                        .shadow(6.dp, RoundedCornerShape(26.dp)),
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFF1E5144),
                    border = ButtonDefaults.outlinedButtonBorder.copy(
                        brush = androidx.compose.ui.graphics.SolidColor(Color(0xFF7DD3FC)),
                        width = 2.dp
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF1E5144), Color(0xFF0F4739))
                                )
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 12.dp, start = 14.dp, end = 14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_widget_fire_badge),
                                    contentDescription = "Flame Badge",
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "$userStreak Days",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }

                            Text(
                                text = "Keep it going",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFE8F5E9),
                                modifier = Modifier.padding(start = 2.dp, top = 2.dp)
                            )

                            Spacer(modifier = Modifier.weight(1f))

                            Image(
                                painter = painterResource(id = R.drawable.ic_widget_dino_fossil),
                                contentDescription = "Fossil Dino Sand Dunes",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(95.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Tactile3DButton(
                text = if (isSquareAdded) "Added • Add Another" else "Add to Home Screen",
                onClick = {
                    handlePinWidget(DinoSquareStreakWidgetProvider::class.java)
                },
                modifier = Modifier.fillMaxWidth(),
                baseColor = Color(0xFF0F4739),
                shadowColor = Color(0xFF10392D),
                height = 50.dp,
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Help Card for Phones that block automatic Home Screen Shortcuts
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFF0FDF4),
                border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showTroubleshootDialog = true }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = Color(0xFF0F4739),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Widget not showing on Home Screen?",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color(0xFF0F4739)
                        )
                        Text(
                            text = "Tap here to enable Home Screen Shortcut permission or view manual steps",
                            fontSize = 11.5.sp,
                            color = Color(0xFF166534)
                        )
                    }
                }
            }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showTroubleshootDialog) {
        Dialog(onDismissRequest = { showTroubleshootDialog = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                border = BorderStroke(2.dp, Color(0xFF0F4739)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Text(
                        text = "How to Show Widget on Your Phone",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F4739)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Some phones (Xiaomi/Redmi, Vivo, Oppo, Realme) block apps from adding widgets automatically until 'Home Screen Shortcuts' permission is allowed, or if 'Lock Home Screen Layout' is turned ON.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF334155),
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Option 1: Enable Permission (Recommended)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = Color(0xFF0F4739)
                            )
                            Text(
                                text = "Tap 'Open Permission Settings' below -> Other Permissions -> Allow 'Home screen shortcuts'.",
                                fontSize = 12.sp,
                                color = Color(0xFF475569)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Option 2: Add Directly from Home Screen",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = Color(0xFF0F4739)
                            )
                            Text(
                                text = "1. Go to your phone's Home Screen\n2. Long-press on an empty space (or pinch with 2 fingers)\n3. Tap 'Widgets' -> find 'AceYourExam' -> drag Dino to your screen!",
                                fontSize = 12.sp,
                                color = Color(0xFF475569),
                                lineHeight = 17.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            showTroubleshootDialog = false
                            WidgetHelper.openHomeScreenShortcutSettings(context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F4739)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Open Permission Settings",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 13.5.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(
                        onClick = { showTroubleshootDialog = false },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("Close", fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                    }
                }
            }
        }
    }
}
