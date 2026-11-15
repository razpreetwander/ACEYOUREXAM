package com.example.features.focus

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.AppRepository
import com.example.ui.screens.FocusScreen

/**
 * Isolated Feature Module for the Focus Timer Tab (Bottom Nav Button 2).
 * All timer logic, dial controls, coin rewards, and study statistics
 * belong inside this package (com.example.features.focus).
 * Modifying this feature CANNOT affect Home, Chat, World, or Mock Tests.
 */
@Composable
fun FocusScreenFeature(
    repository: AppRepository,
    modifier: Modifier = Modifier,
    onNavigateToTests: () -> Unit = {}
) {
    FocusScreen(
        repository = repository,
        onNavigateToTests = onNavigateToTests
    )
}
