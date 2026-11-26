package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Renders the mascot avatar with consistent framing across YouScreen, EditProfile, and Profile views:
 * - "full": Entire mascot body visible with clean padding.
 * - "half": Waist-up framing.
 * - "face": Tight close-up focusing only on the mascot's face/head.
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
        "face" -> if (isCircleAvatar) 2.2f else 2.35f
        "half" -> if (isCircleAvatar) 1.48f else 1.55f
        else -> 1f
    }
    val offsetYFactor = when (normalized) {
        "face" -> if (isCircleAvatar) 0.42f else 0.44f
        "half" -> if (isCircleAvatar) 0.20f else 0.22f
        else -> 0f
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
                .padding(if (normalized == "full") fullPadding else 0.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = size.height * offsetYFactor
                }
        )
    }
}
