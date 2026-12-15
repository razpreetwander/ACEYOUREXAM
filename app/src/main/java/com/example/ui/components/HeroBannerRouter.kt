package com.example.ui.components

import android.content.Context
import com.example.data.AppRepository
import com.example.data.LocalVaultCatalogLoader
import org.json.JSONObject

/**
 * Resolves dynamic banner navigation targets (such as resuming an in-progress test
 * or starting an unattempted free practice test tailored to the student's goal).
 */
object HeroBannerRouter {

    /**
     * Returns the testId of an active paused test if one is currently saved in memory
     * or in `ace_your_exam_prefs` ("paused_test"), or `null` when no test is paused.
     */
    fun resolvePausedTestId(context: Context, repository: AppRepository): String? {
        val inMemoryState = repository.testEngine.testState.value
        if (inMemoryState.isPaused && !inMemoryState.isCompleted && inMemoryState.testId.isNotBlank()) {
            return inMemoryState.testId
        }
        val prefs = context.getSharedPreferences("ace_your_exam_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("paused_test", null) ?: return null
        return try {
            val savedId = JSONObject(raw).optString("testId", "").trim()
            savedId.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Picks an unattempted free/demo test id for the "Start TEST" daily banner,
     * preferring tests matching the user's goal/exam before falling back to any free short set.
     */
    fun pickStarterTestId(context: Context, repository: AppRepository): String? {
        val bundle = LocalVaultCatalogLoader.getCachedBundle()
            ?: LocalVaultCatalogLoader.loadSync(context)
            ?: return null

        val attemptedIds = repository.testAttempts.value
            .map { it.testId.removePrefix("firestore_").trim().lowercase() }
            .toSet()

        val unlockedFolderIds = repository.unlockedFolderIds.value
        val purchasedTestIds = repository.purchasedTestIds.value
        val isAllUnlocked = repository.unlockAllTests.value

        val freeTests = bundle.tests.filter { test ->
            !test.isPdf && !test.type.equals("Study Notes", ignoreCase = true) && (
                isAllUnlocked ||
                    (!test.isLocked && (!test.isPaid || test.isFree || test.isDemo || test.isFreeDemo)) ||
                    test.id in purchasedTestIds ||
                    unlockedFolderIds.any {
                        it.equals(test.folderId, ignoreCase = true) ||
                            it.equals(test.bundleFolderId, ignoreCase = true)
                    }
                )
        }
        if (freeTests.isEmpty()) return null

        val goalTokens = repository.userGoal.value
            .lowercase()
            .split(" ", "/", "&", "-", "_")
            .map { it.trim() }
            .filter { it.length >= 2 && it !in setOf("and", "the", "exam", "exams", "govt") }

        val unattempted = freeTests.filter {
            it.id.removePrefix("firestore_").trim().lowercase() !in attemptedIds
        }.ifEmpty { freeTests }

        val goalShortMatch = unattempted.firstOrNull { test ->
            val searchable = "${test.title} ${test.examName}".lowercase()
            goalTokens.any { token -> searchable.contains(token) } &&
                (test.title.contains("short", ignoreCase = true) || test.timeLimitMinutes in 5..25)
        }
        if (goalShortMatch != null) return goalShortMatch.id

        val goalAnyMatch = unattempted.firstOrNull { test ->
            val searchable = "${test.title} ${test.examName}".lowercase()
            goalTokens.any { token -> searchable.contains(token) }
        }
        if (goalAnyMatch != null) return goalAnyMatch.id

        val shortPracticeMatch = unattempted.firstOrNull { test ->
            test.title.contains("short set", ignoreCase = true) ||
                test.title.contains("short practice", ignoreCase = true)
        }
        return (shortPracticeMatch ?: unattempted.firstOrNull())?.id
    }
}
