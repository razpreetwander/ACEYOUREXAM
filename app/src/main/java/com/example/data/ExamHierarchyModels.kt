package com.example.data

/**
 * Represents a folder or sub-exam item loaded dynamically from Firestore `app_directory`.
 */
data class SubExamItem(
    val id: String,
    val name: String,
    val hindiName: String,
    val iconType: String,
    val description: String = "",
    val fullPath: String = "",
    val firestorePath: String = "",
    val parentPath: String = "",
    val parentName: String = "",
    val sectionType: String = "",
    val depth: Int = 3,
    val pathSegments: List<String> = emptyList(),
    val hasChildren: Boolean = false,
    val subfolderNames: List<String> = emptyList(),
    val order: Int = 0,
    val status: String = "ACTIVE"
)
