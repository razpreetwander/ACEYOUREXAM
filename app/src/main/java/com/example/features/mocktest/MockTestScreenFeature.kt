package com.example.features.mocktest

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.AppRepository
import com.example.ui.screens.MockTestScreen

/**
 * Isolated Feature Module for the Mock Test Engine and Test Player.
 * All test timers, question navigation, option selection, score calculation,
 * and result analysis belong inside this package (com.example.features.mocktest).
 * Modifying this feature CANNOT affect Home, Focus, World, Chat, or You.
 */
@Composable
fun MockTestScreenFeature(
    repository: AppRepository,
    testId: String,
    modifier: Modifier = Modifier,
    onClose: () -> Unit = {}
) {
    MockTestScreen(
        repository = repository,
        testId = testId,
        onClose = onClose
    )
}
