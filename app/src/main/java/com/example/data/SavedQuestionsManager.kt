package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SavedQuestionItem(
    val id: String,
    val testId: String,
    val testTitle: String,
    val questionText: String,
    val options: List<String>,
    val correctOptionIndex: Int,
    val explanation: String = "",
    val savedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Local Saved Questions Vault (0 Firestore reads).
 * Lets students bookmark important/wrong questions during solution review for quick revision.
 */
object SavedQuestionsManager {
    private const val PREFS_NAME = "ace_saved_questions_vault"
    private const val KEY_LIST = "saved_questions_json"

    private val _savedQuestions = MutableStateFlow<List<SavedQuestionItem>>(emptyList())
    val savedQuestions: StateFlow<List<SavedQuestionItem>> = _savedQuestions.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_LIST, null) ?: return
            val arr = JSONArray(raw)
            val list = mutableListOf<SavedQuestionItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val optsArr = obj.optJSONArray("options") ?: JSONArray()
                val opts = List(optsArr.length()) { idx -> optsArr.optString(idx) }
                list.add(
                    SavedQuestionItem(
                        id = obj.optString("id"),
                        testId = obj.optString("testId"),
                        testTitle = obj.optString("testTitle"),
                        questionText = obj.optString("questionText"),
                        options = opts,
                        correctOptionIndex = obj.optInt("correctOptionIndex", 0),
                        explanation = obj.optString("explanation", ""),
                        savedAtMillis = obj.optLong("savedAtMillis", 0L)
                    )
                )
            }
            _savedQuestions.value = list
        } catch (_: Exception) {}
    }

    fun isSaved(context: Context, questionId: String): Boolean {
        ensureLoaded(context)
        return _savedQuestions.value.any { it.id == questionId }
    }

    fun toggleSave(context: Context, item: SavedQuestionItem): Boolean {
        ensureLoaded(context)
        val current = _savedQuestions.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == item.id }
        val nowSaved: Boolean
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            nowSaved = false
        } else {
            current.add(0, item)
            nowSaved = true
        }
        _savedQuestions.value = current
        persist(context, current)
        return nowSaved
    }

    private fun persist(context: Context, list: List<SavedQuestionItem>) {
        try {
            val arr = JSONArray()
            list.take(300).forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("testId", item.testId)
                        put("testTitle", item.testTitle)
                        put("questionText", item.questionText)
                        put("options", JSONArray(item.options))
                        put("correctOptionIndex", item.correctOptionIndex)
                        put("explanation", item.explanation)
                        put("savedAtMillis", item.savedAtMillis)
                    }
                )
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LIST, arr.toString())
                .apply()
        } catch (_: Exception) {}
    }
}
