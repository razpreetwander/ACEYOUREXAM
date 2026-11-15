package com.example.features.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.AppRepository
import com.example.ui.screens.FriendsScreen

/**
 * Isolated Feature Module for the Friends / Chat Tab (Bottom Nav Button 4).
 * All direct messaging, attachments, voice notes, friend requests, and study chats
 * belong inside this package (com.example.features.chat).
 * Modifying this feature CANNOT affect Home, Focus, World, or Mock Tests.
 */
@Composable
fun ChatScreenFeature(
    repository: AppRepository,
    modifier: Modifier = Modifier,
    initialActiveUserId: String? = null,
    onClearInitialActiveUser: () -> Unit = {},
    onOpenProfile: (String) -> Unit = {},
    onActiveChatChanged: (Boolean) -> Unit = {}
) {
    FriendsScreen(
        repository = repository,
        initialActiveUserId = initialActiveUserId,
        onClearInitialActiveUser = onClearInitialActiveUser,
        onOpenProfile = onOpenProfile,
        onActiveChatChanged = onActiveChatChanged
    )
}
