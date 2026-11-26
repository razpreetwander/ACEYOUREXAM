package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Renders the mascot avatar with consistent framing across YouScreen, EditProfile, and Profile views:
 * - "full": Entire mascot body visible with clean padding.
 * - "half": Waist-up framing anchored near upper torso so head/hat never clip.
 * - "face": Tight close-up anchored at the head/horns (14% from top) so the top is never cut off.
 */
@Composable
fun MascotAvatarImage(
    resId: Int,
    cropMode: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    isCircleAvatar: Boolean = false,
    fullPadding: Dp = 8.dp
) {
    val normalized = cropMode.lowercase()
    val scale = when (normalized) {
        "face" -> if (isCircleAvatar) 1.68f else 1.75f
        "half" -> if (isCircleAvatar) 1.35f else 1.40f
        else -> 1f
    }
    val origin = when (normalized) {
        "face" -> TransformOrigin(0.5f, 0.08f)
        "half" -> TransformOrigin(0.5f, 0.22f)
        else -> TransformOrigin.Center
    }

    Box(
        modifier = modifier.clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (normalized == "full") fullPadding else 4.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = origin
                }
        )
    }
}
