package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppRepository
import com.example.ui.components.Tactile3DButton
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceGreenDark
import com.example.ui.theme.AceTextDark
import com.example.ui.theme.MinecraftFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetTargetScreen(
    repository: AppRepository,
    onBack: () -> Unit,
    onGoToFocus: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val dailyStudyTargetMinutes by repository.dailyStudyTargetMinutes.collectAsState()
    val todayStudyMinutes by repository.todayStudyMinutes.collectAsState()
    
    var selectedMins by remember { mutableStateOf(dailyStudyTargetMinutes) }
    val options = listOf(30, 45, 60, 90, 120, 180, 240, 300, 360, 420, 480)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "Daily Study Target",
                        fontFamily = MinecraftFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.White
                )
            )
        },
        containerColor = Color(0xFFF8FAFC)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 3D Elevated Main Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                // 3D Bottom Bevel Shadow
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(y = 6.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xFFEA580C).copy(alpha = 0.8f))
                )

                // Top Card Face
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xFFEA580C),
                    border = androidx.compose.foundation.BorderStroke(2.dp, Color(0xFFFF9D66))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "SET YOUR GOAL",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White.copy(alpha = 0.9f),
                            letterSpacing = 2.sp
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$selectedMins",
                                fontSize = 64.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                fontFamily = MinecraftFontFamily
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "MINS",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }

                        Text(
                            text = "Daily consistent practice leads to success!",
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.95f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(30.dp))

            Text(
                text = "Choose your target",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = AceTextDark,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 3D Elevated Selection Grid
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = 3,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                options.forEach { mins ->
                    val isSelected = selectedMins == mins
                    
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clickable { selectedMins = mins }
                    ) {
                        // 3D Bevel
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .offset(y = 5.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSelected) AceGreenDark else Color(0xFFCBD5E1))
                        )
                        
                        // Face
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSelected) AceGreen else Color.White)
                                .border(
                                    2.dp,
                                    if (isSelected) Color(0xFF34D399).copy(alpha = 0.8f) else Color(0xFFE2E8F0),
                                    RoundedCornerShape(16.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$mins m",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isSelected) Color.White else AceTextDark
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(40.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Outlined 3D look
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clickable { onGoToFocus() }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .offset(y = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0F4739).copy(alpha = 0.2f))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .border(2.dp, Color(0xFF0F4739), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayArrow, null, tint = Color(0xFF0F4739))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Study Now", fontWeight = FontWeight.Bold, color = Color(0xFF0F4739))
                        }
                    }
                }

                Tactile3DButton(
                    text = "Save Target",
                    onClick = {
                        repository.setDailyStudyTargetMinutes(selectedMins)
                        onBack()
                    },
                    modifier = Modifier.weight(1.2f),
                    height = 52.dp,
                    baseColor = Color(0xFF0F4739),
                    shadowColor = Color(0xFF10392D)
                )
            }
            
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
