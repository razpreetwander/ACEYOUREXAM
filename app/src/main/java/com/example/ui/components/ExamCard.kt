package com.example.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.*

fun parseHexColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        val cleanHex = if (hex.startsWith("#")) hex else "#$hex"
        Color(android.graphics.Color.parseColor(cleanHex))
    } catch (_: Exception) {
        fallback
    }
}

/**
 * Tactile 3D Exam Card ("Ubhra Hua 3D Card")
 * Employs 4px solid bottom bevel extrusion shadow, vibrant accent borders,
 * tactile spring compression, and crisp 3D styling matching SchoolClassCard.
 */
@Composable
fun ExamCard(
    name: String,
    iconType: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    badgeColor: String? = null,
    iconBgColorHex: String? = null,
    iconUrl: String? = null
) {
    val resolvedIcon = remember(iconType, name) {
        resolveFolderIconType(iconType, name)
    }

    val (defaultIconBgColor, accentColor, shadowColor) = when (resolvedIcon) {
        "shield", "ssc" -> Triple(Color(0xFFDCFCE7), Color(0xFF16A34A), Color(0xFF15803D))
        "train", "railway" -> Triple(Color(0xFFE0F2FE), Color(0xFF0284C7), Color(0xFF0369A1))
        "swords", "defence" -> Triple(Color(0xFFFEF3C7), Color(0xFFD97706), Color(0xFFB45309))
        "columns", "upsc" -> Triple(Color(0xFFEEF2FF), Color(0xFF4F46E5), Color(0xFF3730A3))
        "building", "pcs" -> Triple(Color(0xFFECFDF5), Color(0xFF059669), Color(0xFF047857))
        "certificate", "psssb" -> Triple(Color(0xFFFFF7ED), Color(0xFFEA580C), Color(0xFFC2410C))
        "clipboard", "cet", "mock_test" -> Triple(Color(0xFFF0F9FF), Color(0xFF0284C7), Color(0xFF0369A1))
        "police", "punjab_police" -> Triple(Color(0xFFEFF6FF), Color(0xFF2563EB), Color(0xFF1D4ED8))
        "bars", "jail_warder" -> Triple(Color(0xFFF1F5F9), Color(0xFF475569), Color(0xFF334155))
        "book", "teacher" -> Triple(Color(0xFFFFF7ED), Color(0xFFD97706), Color(0xFFB45309))
        "rocket", "neet_jee" -> Triple(Color(0xFFFAF5FF), Color(0xFF9333EA), Color(0xFF7E22CE))
        "rupee", "econ" -> Triple(Color(0xFFDCFCE7), Color(0xFF15803D), Color(0xFF166534))
        "gavel", "polity" -> Triple(Color(0xFFF3E8FF), Color(0xFF7E22CE), Color(0xFF6B21A8))
        "medical" -> Triple(Color(0xFFFDF2F8), Color(0xFFDB2777), Color(0xFFBE185D))
        "computer" -> Triple(Color(0xFFE0F2FE), Color(0xFF0369A1), Color(0xFF075985))
        "leaf", "env" -> Triple(Color(0xFFDCFCE7), Color(0xFF16A34A), Color(0xFF15803D))
        "trophy", "pyq", "practice" -> Triple(Color(0xFFFEF3C7), Color(0xFFD97706), Color(0xFFB45309))
        "school", "10th", "10th_level" -> Triple(Color(0xFFDCFCE7), Color(0xFF059669), Color(0xFF047857))
        "+2", "12th", "workspace_premium" -> Triple(Color(0xFFEEF2FF), Color(0xFF4338CA), Color(0xFF312E81))
        "calculate", "pi", "math" -> Triple(Color(0xFFFFF7ED), Color(0xFFEA580C), Color(0xFFC2410C))
        "psychology", "brain" -> Triple(Color(0xFFFDF2F8), Color(0xFFDB2777), Color(0xFF9D174D))
        "landmark", "gk", "helmet" -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), Color(0xFF92400E))
        "globe", "geo", "atom", "flask", "dna" -> Triple(Color(0xFFECFEFF), Color(0xFF0891B2), Color(0xFF0E7490))
        else -> {
            val palettes = listOf(
                Triple(Color(0xFFDCFCE7), Color(0xFF16A34A), Color(0xFF15803D)),
                Triple(Color(0xFFEFF6FF), Color(0xFF2563EB), Color(0xFF1D4ED8)),
                Triple(Color(0xFFFEF3C7), Color(0xFFD97706), Color(0xFFB45309)),
                Triple(Color(0xFFEEF2FF), Color(0xFF4F46E5), Color(0xFF3730A3)),
                Triple(Color(0xFFFFF7ED), Color(0xFFEA580C), Color(0xFFC2410C)),
                Triple(Color(0xFFF0F9FF), Color(0xFF0284C7), Color(0xFF0369A1))
            )
            palettes[kotlin.math.abs(name.hashCode()) % palettes.size]
        }
    }

    val iconBgColor = if (!iconBgColorHex.isNullOrBlank()) {
        parseHexColor(iconBgColorHex, defaultIconBgColor)
    } else {
        defaultIconBgColor
    }

    val validHttpIconUrl = remember(iconUrl) {
        val trimmed = iconUrl?.trim().orEmpty()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            null
        }
    }
    val localLogoAsset = remember(name) {
        BrandLogoResolver.resolveLogoAssetUri(name)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pushOffset by animateDpAsState(
        targetValue = if (isPressed) 4.dp else 0.dp,
        animationSpec = tween(durationMillis = 60),
        label = "exam_card_push"
    )

    Box(
        modifier = modifier
            .testTag("exam_card_$resolvedIcon")
            .padding(bottom = 4.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        // 3D Bottom Bevel Shadow Extrusion ("Ubhra Hua" Layer)
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 4.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(shadowColor.copy(alpha = 0.85f))
        )

        // Top Card Face (Presses down on click)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = pushOffset)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White)
                .border(
                    width = 1.5.dp,
                    color = accentColor.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hasLocalLogo = validHttpIconUrl == null && localLogoAsset != null
                // Exam Category Icon Container with 3D Ring
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(percent = if (hasLocalLogo) 20 else 32))
                        .then(
                            if (hasLocalLogo) {
                                Modifier
                            } else {
                                Modifier
                                    .background(iconBgColor)
                                    .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (validHttpIconUrl != null) {
                        AceCategoryVectorIcon(
                            iconType = resolvedIcon,
                            folderName = name,
                            modifier = Modifier.size(26.dp)
                        )
                        AsyncImage(
                            model = validHttpIconUrl,
                            contentDescription = name,
                            modifier = Modifier.size(26.dp)
                        )
                    } else if (localLogoAsset != null) {
                        BrandLogoImage(
                            assetUri = localLogoAsset,
                            contentDescription = name,
                            cornerPercent = 20
                        )
                    } else {
                        AceCategoryVectorIcon(
                            iconType = resolvedIcon,
                            folderName = name,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    if (!badgeText.isNullOrBlank()) {
                        val bBgColor = parseHexColor(badgeColor, accentColor)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(bBgColor)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = badgeText,
                                color = Color.White,
                                fontSize = 8.sp,
                                lineHeight = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    Text(
                        text = name,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark,
                        maxLines = 3,
                        softWrap = true
                    )
                }
            }
        }
    }
}
