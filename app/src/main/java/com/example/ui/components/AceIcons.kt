package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Reusable crisp vector badge & icon helpers replacing raw Unicode emojis
 * so the UI looks cohesive across all Android devices.
 */
@Composable
fun VectorIconBadge(
    icon: ImageVector,
    tint: Color,
    backgroundColor: Color,
    borderColor: Color = tint.copy(alpha = 0.22f),
    size: Dp = 32.dp,
    iconSize: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun RankMedallionBadge(rank: Int, modifier: Modifier = Modifier) {
    val (bg, fg, border) = when (rank) {
        1 -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), Color(0xFFF59E0B))
        2 -> Triple(Color(0xFFF1F5F9), Color(0xFF475569), Color(0xFF94A3B8))
        3 -> Triple(Color(0xFFFFEDD5), Color(0xFFC2410C), Color(0xFFFB923C))
        else -> Triple(Color(0xFFF8FAFC), Color(0xFF64748B), Color(0xFFE2E8F0))
    }
    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.2.dp, border),
        modifier = modifier.size(32.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (rank in 1..3) {
                Icon(
                    imageVector = Icons.Rounded.WorkspacePremium,
                    contentDescription = "Rank #$rank",
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Text(
                    text = "#$rank",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = fg
                )
            }
        }
    }
}

@Composable
fun IconLabelChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    backgroundColor: Color,
    borderColor: Color = tint.copy(alpha = 0.25f),
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = tint
            )
        }
    }
}
