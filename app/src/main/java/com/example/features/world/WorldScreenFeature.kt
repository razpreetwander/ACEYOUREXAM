package com.example.features.world

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.AppRepository
import com.example.ui.screens.WorldScreen

/**
 * Isolated Feature Module for the World Tab (Bottom Nav Button 3).
 * All streak calendars, global leaderboards, friend challenges, and badges
 * belong inside this package (com.example.features.world).
 * Modifying this feature CANNOT affect Home, Focus, Chat, or Mock Tests.
 */
@Composable
fun WorldScreenFeature(
    repository: AppRepository,
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit = {},
    onNavigateToChat: (String) -> Unit = {},
    onOpenProfile: (String) -> Unit = {}
) {
    WorldScreen(
        repository = repository,
        onBackClick = onBackClick,
        onNavigateToChat = onNavigateToChat,
        onOpenProfile = onOpenProfile
    )
}
