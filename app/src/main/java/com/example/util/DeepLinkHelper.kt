package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Handles shareable test deep links:
 * - https://aceyourexam.com/test/<testId>
 * - aceyourexam://test/<testId>
 * - ?testId=<testId>
 */
object DeepLinkHelper {
    private const val WEB_HOST = "aceyourexam.com"
    private const val CUSTOM_SCHEME = "aceyourexam"

    fun extractTestIdFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        val extraTestId = intent.getStringExtra("deep_link_test_id")?.trim()
        if (!extraTestId.isNullOrBlank()) return extraTestId

        val data: Uri = intent.data ?: return null
        val queryTestId = data.getQueryParameter("testId")?.trim()
        if (!queryTestId.isNullOrBlank()) return queryTestId

        val scheme = data.scheme?.lowercase().orEmpty()
        val host = data.host?.lowercase().orEmpty()
        val segments = data.pathSegments ?: emptyList()

        return when {
            scheme == CUSTOM_SCHEME && host == "test" -> segments.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
            (scheme == "https" || scheme == "http") && (host == WEB_HOST || host == "www.$WEB_HOST") -> {
                val testIdx = segments.indexOf("test")
                if (testIdx >= 0 && testIdx + 1 < segments.size) {
                    segments[testIdx + 1].trim().takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }
            else -> null
        }
    }

    fun buildShareUrl(testId: String): String {
        val cleanId = Uri.encode(testId.trim())
        return "https://$WEB_HOST/test/$cleanId"
    }

    fun shareTestLink(context: Context, testTitle: String, testId: String) {
        val shareUrl = buildShareUrl(testId)
        val deepLink = "$CUSTOM_SCHEME://test/${Uri.encode(testId.trim())}"
        val shareText = buildString {
            appendLine("Practice \"$testTitle\" on AceYourExam!")
            appendLine()
            appendLine("Open Test: $shareUrl")
            append("Direct App Link: $deepLink")
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, testTitle)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Test via")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
