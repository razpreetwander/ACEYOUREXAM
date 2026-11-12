package com.example.features.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.AppRepository
import com.example.ui.screens.LessonScreen
import com.example.ui.screens.MainExamSection

/**
 * Isolated Feature Module for the Home Tab (Bottom Nav Button 1).
 * All UI, customizations, and changes related strictly to the Home Page
 * belong inside this package (com.example.features.home).
 * Modifying this feature CANNOT affect Chat, Focus, World, or Mock Tests.
 */
@Composable
fun HomeScreenFeature(
    repository: AppRepository,
    modifier: Modifier = Modifier,
    onExamClick: (com.example.ui.screens.ExamItem) -> Unit = {},
    onSubjectClick: (com.example.ui.screens.SubjectItem) -> Unit = {},
    onFeatureClick: (String) -> Unit = {},
    onCategoryChanged: (MainExamSection) -> Unit = {},
    onOpenDrawer: () -> Unit = {}
) {
    LessonScreen(
        repository = repository,
        onExamClick = onExamClick,
        onSubjectClick = onSubjectClick,
        onFeatureClick = onFeatureClick,
        onCategoryChanged = onCategoryChanged,
        onOpenDrawer = onOpenDrawer
    )
}
