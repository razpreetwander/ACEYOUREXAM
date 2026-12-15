package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest

/**
 * Renders a bundled SVG brand logo (`file:///android_asset/vault_media/logos/...svg`)
 * clipped to match its native rounded-tile geometry (`rx = 100 / 512`).
 */
@Composable
fun BrandLogoImage(
    assetUri: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerPercent: Int = 20
) {
    val context = LocalContext.current
    val request = remember(context, assetUri) {
        ImageRequest.Builder(context)
            .data(assetUri)
            .decoderFactory(SvgDecoder.Factory())
            .crossfade(false)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(percent = cornerPercent))
    )
}
