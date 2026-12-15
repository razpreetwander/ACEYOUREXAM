package com.example.features.you

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.AppRepository
import com.example.ui.screens.YouScreen

/**
 * Isolated Feature Module for the You / Profile Tab (Bottom Nav Button 5).
 * All user profile management, daily targets, passkeys, themes, and personal stats
 * belong inside this package (com.example.features.you).
 * Modifying this feature CANNOT affect Home, Focus, World, or Chat.
 */
@Composable
fun YouScreenFeature(
    repository: AppRepository,
    modifier: Modifier = Modifier,
    initialDinoAction: String? = null,
    initialDinoActionSeq: Int = 0,
    onConsumeInitialDinoAction: () -> Unit = {},
    onNavigate: (String) -> Unit = {},
    onOpenTest: (String) -> Unit = {}
) {
    YouScreen(
        repository = repository,
        initialDinoAction = initialDinoAction,
        initialDinoActionSeq = initialDinoActionSeq,
        onConsumeInitialDinoAction = onConsumeInitialDinoAction,
        onNavigate = onNavigate,
        onOpenTest = onOpenTest
    )
}
