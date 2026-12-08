package com.example.data

import android.content.Context
import android.util.Log
import com.example.util.LanguageUtils
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Lazily decrypts individual test packs (`vault/tests/<id>.bin`) only when a student opens
 * a specific test, keeping startup memory footprint tiny.
 */
object LocalVaultTestLoader {
    private const val TAG = "LocalVaultTestLoader"

    data class VaultTestPayload(
        val testId: String,
        val title: String,
        val durationSeconds: Int,
        val marksPerCorrect: Double,
        val negativeMarks: Double,
        val totalMarks: Double,
        val testType: String,
        val subject: String,
        val topic: String,
        val folderPath: String,
        val showCalculator: Boolean,
        val declaredLanguages: List<String>,
        val questionMaps: List<Map<String, Any>>
    )

    fun loadTestPayload(context: Context, testIdOrTitle: String): VaultTestPayload? {
        val clean = testIdOrTitle.trim()
        if (clean.isEmpty()) return null

        val candidatePaths = linkedSetOf<String>()
        LocalVaultCatalogLoader.resolveAssetPath(clean)?.let { path ->
            if (!path.startsWith("vault/notes/")) candidatePaths.add(path)
        }
        candidatePaths.add("${LocalModeConfig.LOCAL_VAULT_ASSET_DIR}/tests/$clean.bin")
        candidatePaths.add("${LocalModeConfig.LOCAL_VAULT_ASSET_DIR}/tests/${clean.lowercase(Locale.ROOT)}.bin")

        for (assetPath in candidatePaths) {
            val rawJson = LocalVaultCrypto.readAssetUtf8(context.applicationContext, assetPath) ?: continue
            return try {
                parseTestJson(clean, rawJson)
            } catch (t: Throwable) {
                Log.e(TAG, "Error parsing decrypted test asset $assetPath: ${t.message}", t)
                null
            }
        }
        return null
    }

    private fun parseTestJson(fallbackId: String, rawJson: String): VaultTestPayload {
        val root = JSONObject(rawJson)
        val qArr = root.optJSONArray("questions") ?: JSONArray()
        val questionMaps = ArrayList<Map<String, Any>>(qArr.length())
        for (i in 0 until qArr.length()) {
            val qObj = qArr.optJSONObject(i) ?: continue
            questionMaps.add(jsonObjectToMap(qObj))
        }

        val durationMins = root.optInt("durationMinutes", 60).coerceAtLeast(1)
        val posMarks = root.optDouble("positiveMarks", 1.0)
        val negMarks = root.optDouble("negativeMarks", 0.0)
        val totalMarks = root.optDouble("totalMarks", questionMaps.size * posMarks)
        val langsArr = root.optJSONArray("languages")
        val declaredLangs = if (langsArr != null) {
            List(langsArr.length()) { idx -> LanguageUtils.normalizeLanguage(langsArr.optString(idx)) }
                .filter { it.isNotBlank() }
                .distinct()
        } else {
            emptyList()
        }

        return VaultTestPayload(
            testId = root.optString("id", fallbackId).ifBlank { fallbackId },
            title = root.optString("title", fallbackId).ifBlank { fallbackId },
            durationSeconds = durationMins * 60,
            marksPerCorrect = posMarks,
            negativeMarks = negMarks,
            totalMarks = totalMarks,
            testType = root.optString("testType", "Mock Test"),
            subject = root.optString("subject", "General"),
            topic = root.optString("topic", ""),
            folderPath = root.optString("folderPath", ""),
            showCalculator = root.optBoolean("showCalculator", false),
            declaredLanguages = declaredLangs,
            questionMaps = questionMaps
        )
    }

    internal fun jsonObjectToMap(obj: JSONObject): Map<String, Any> {
        val map = LinkedHashMap<String, Any>(obj.length())
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = obj.opt(key)
            if (value != null && value !== JSONObject.NULL) {
                convertJsonValue(value)?.let { map[key] = it }
            }
        }
        return map
    }

    private fun jsonArrayToList(arr: JSONArray): List<Any> {
        val list = ArrayList<Any>(arr.length())
        for (i in 0 until arr.length()) {
            val value = arr.opt(i)
            if (value != null && value !== JSONObject.NULL) {
                convertJsonValue(value)?.let { list.add(it) }
            }
        }
        return list
    }

    private fun convertJsonValue(value: Any): Any? = when (value) {
        is JSONObject -> jsonObjectToMap(value)
        is JSONArray -> jsonArrayToList(value)
        JSONObject.NULL -> null
        else -> value
    }
}
