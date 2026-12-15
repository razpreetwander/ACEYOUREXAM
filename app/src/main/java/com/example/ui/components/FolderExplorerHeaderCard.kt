package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AceGreenDark

/**
 * Rich Folder Hero Card displayed inside opened exam/subject folders to give
 * every folder drill-down clear context, visual warmth, and live progress feedback.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FolderExplorerHeaderCard(
    title: String,
    subtitle: String = "",
    iconType: String = "folder",
    depthLabel: String = "FOLDER",
    accentColor: Color = Color(0xFF0F766E),
    subfolderCount: Int = 0,
    testCount: Int = 0,
    demoCount: Int = 0,
    completedCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val deepGradientEnd = Color(
        red = (accentColor.red * 0.62f).coerceIn(0f, 1f),
        green = (accentColor.green * 0.62f).coerceIn(0f, 1f),
        blue = (accentColor.blue * 0.68f).coerceIn(0f, 1f),
        alpha = 1f
    )
    val safeCompleted = completedCount.coerceIn(0, testCount.coerceAtLeast(0))
    val rawRatio = if (testCount > 0) safeCompleted.toFloat() / testCount.toFloat() else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = rawRatio.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "folder_hero_progress"
    )

    ScreenEnterMotion(
        style = EntranceStyle.ZOOM_POP,
        triggerKey = "$title|$subfolderCount|$testCount",
        modifier = modifier.fillMaxWidth()
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
            shadowElevation = 4.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(accentColor, deepGradientEnd)
                        )
                    )
            ) {
                // Static decorative soft geometry for depth (zero infinite loop cost)
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.10f),
                        radius = size.height * 0.72f,
                        center = Offset(size.width * 0.94f, size.height * 0.12f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.06f),
                        radius = size.height * 0.45f,
                        center = Offset(size.width * 0.78f, size.height * 0.95f)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 15.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val headerLogoAsset = androidx.compose.runtime.remember(title) {
                            BrandLogoResolver.resolveLogoAssetUri(title)
                        }
                        if (headerLogoAsset != null) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(percent = 20))
                            ) {
                                BrandLogoImage(
                                    assetUri = headerLogoAsset,
                                    contentDescription = title,
                                    cornerPercent = 20
                                )
                            }
                        } else {
                            Surface(
                                modifier = Modifier.size(54.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                shadowElevation = 2.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    AceCategoryVectorIcon(
                                        iconType = iconType,
                                        folderName = title,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(13.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = depthLabel.uppercase(),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(5.dp))

                            Text(
                                text = title,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 22.sp
                            )

                            if (subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = subtitle,
                                    fontSize = 11.5.sp,
                                    color = Color.White.copy(alpha = 0.84f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (subfolderCount > 0) {
                            FolderStatBadge(
                                icon = Icons.Default.FolderOpen,
                                label = "$subfolderCount Folder${if (subfolderCount == 1) "" else "s"}"
                            )
                        }
                        if (testCount > 0) {
                            FolderStatBadge(
                                icon = Icons.Default.Quiz,
                                label = "$testCount Test${if (testCount == 1) "" else "s"}"
                            )
                        }
                        if (demoCount > 0) {
                            FolderStatBadge(
                                icon = Icons.Default.Star,
                                label = "$demoCount Free Demo",
                                highlightBg = Color(0xFFFEF3C7),
                                highlightFg = Color(0xFF92400E)
                            )
                        }
                        if (safeCompleted > 0) {
                            FolderStatBadge(
                                icon = Icons.Default.CheckCircle,
                                label = "$safeCompleted Done",
                                highlightBg = Color(0xFFDCFCE7),
                                highlightFg = AceGreenDark
                            )
                        }
                    }

                    if (testCount > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val percent = (rawRatio * 100f).toInt().coerceIn(0, 100)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Folder Progress",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                            Text(
                                text = "$safeCompleted/$testCount • $percent%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.24f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress.coerceAtLeast(if (safeCompleted > 0) 0.04f else 0f))
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFA7F3D0))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderStatBadge(
    icon: ImageVector,
    label: String,
    highlightBg: Color = Color.White.copy(alpha = 0.18f),
    highlightFg: Color = Color.White
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = highlightBg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = highlightFg,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = highlightFg
            )
        }
    }
}
