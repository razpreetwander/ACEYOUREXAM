package com.example.features.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.AppRepository
import com.example.data.ExamCategory
import com.example.data.SubjectCategory
import com.example.ui.screens.LessonScreen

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
    onExamClick: (ExamCategory) -> Unit = {},
    onSubjectClick: (SubjectCategory) -> Unit = {},
    onFeatureClick: (String) -> Unit = {}
) {
    LessonScreen(
        repository = repository,
        onExamClick = onExamClick,
        onSubjectClick = onSubjectClick,
        onFeatureClick = onFeatureClick
    )
}
