package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

enum class AppTab(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val activeColor: Color
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home, Color(0xFF0F4739)),
    FOCUS("Focus", Icons.Filled.HourglassBottom, Icons.Outlined.HourglassEmpty, Color(0xFF0F4739)),
    WORLD("World", Icons.Filled.Leaderboard, Icons.Outlined.Leaderboard, Color(0xFF0F4739)),
    CHAT("Chat", Icons.Filled.Chat, Icons.Outlined.Chat, Color(0xFF0F4739)),
    YOU("You", Icons.Filled.AccountCircle, Icons.Outlined.AccountCircle, Color(0xFF0F4739));

    companion object {
        val LESSON: AppTab get() = HOME
        val FRIENDS: AppTab get() = CHAT
    }
}

/**
 * Transparent floating bottom navigation bar with clean icons and Netflix profile avatar for 'You'.
 */
@Composable
fun BottomNavBar(
    currentTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .shadow(
                elevation = 16.dp,
                spotColor = Color(0x220F4739),
                ambientColor = Color(0x110F4739)
            ),
        color = Color.White.copy(alpha = 0.95f),
        border = ButtonDefaults.outlinedButtonBorder.copy(
            brush = androidx.compose.ui.graphics.SolidColor(Color(0xFFE2E8F0)),
            width = 1.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTab.values().forEach { tab ->
                val isSelected = currentTab == tab
                val iconColor by animateColorAsState(
                    targetValue = if (isSelected) Color(0xFF0F4739) else Color(0xFF64748B),
                    animationSpec = tween(250),
                    label = "icon_color"
                )
                val pillBgColor by animateColorAsState(
                    targetValue = if (isSelected) Color(0xFFE8F5E9) else Color.Transparent,
                    animationSpec = tween(220),
                    label = "pill_bg"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.12f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "nav_icon_scale"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            onClick = { onTabSelected(tab) }
                        )
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .testTag("nav_tab_${tab.name.lowercase()}")
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillBgColor)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        when (tab) {
                            AppTab.HOME -> {
                                Icon(
                                    imageVector = if (isSelected) Icons.Filled.Home else Icons.Outlined.Home,
                                    contentDescription = "Home",
                                    tint = iconColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            AppTab.FOCUS -> {
                                Icon(
                                    imageVector = if (isSelected) Icons.Filled.HourglassBottom else Icons.Outlined.HourglassEmpty,
                                    contentDescription = "Focus",
                                    tint = iconColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            AppTab.WORLD -> {
                                Icon(
                                    imageVector = if (isSelected) Icons.Filled.Leaderboard else Icons.Outlined.Leaderboard,
                                    contentDescription = "World",
                                    tint = iconColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            AppTab.CHAT -> {
                                Icon(
                                    imageVector = if (isSelected) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = "Chat",
                                    tint = iconColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            AppTab.YOU -> {
                                // Netflix-style profile avatar box with rounded square shape
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) Color(0xFF0F4739) else Color(0xFFE50914))
                                        .padding(2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = "You",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = tab.title,
                            fontFamily = MinecraftFontFamily,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = iconColor,
                            letterSpacing = 0.2.sp
                        )
                    }
                }
            }
        }
    }
}
