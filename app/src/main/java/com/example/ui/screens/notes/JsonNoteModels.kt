package com.example.ui.screens.notes

import android.content.Context
import com.example.data.LocalModeConfig
import com.example.data.LocalVaultCatalogLoader
import com.example.data.LocalVaultCrypto
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class JsonNoteTableRow(
    val label: String,
    val value: String
)

data class JsonNoteSection(
    val heading: String,
    val summary: String = "",
    val bullets: List<String> = emptyList(),
    val keyPoints: List<String> = emptyList(),
    val formulasOrTables: List<JsonNoteTableRow> = emptyList(),
    val tip: String = ""
)

data class JsonNoteDocument(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val subject: String = "",
    val examTag: String = "",
    val languages: List<String> = listOf("en"),
    val estimatedReadMins: Int = 8,
    val sections: List<JsonNoteSection> = emptyList(),
    val quickRevisionOneLiners: List<String> = emptyList()
)

object LocalVaultNoteLoader {

    fun isJsonNoteItem(id: String, type: String, pdfUrl: String): Boolean {
        return pdfUrl.startsWith("vault://", ignoreCase = true) ||
            id.startsWith(LocalModeConfig.NOTE_ID_PREFIX, ignoreCase = true) ||
            type.equals(LocalModeConfig.NOTE_TYPE, ignoreCase = true)
    }

    fun loadNoteDocument(
        context: Context,
        noteId: String,
        pdfUrl: String = ""
    ): JsonNoteDocument? {
        val candidates = linkedSetOf<String>()
        if (pdfUrl.startsWith("vault://", ignoreCase = true)) {
            candidates.add("${LocalModeConfig.LOCAL_VAULT_ASSET_DIR}/${pdfUrl.removePrefix("vault://").trimStart('/')}")
        }
        LocalVaultCatalogLoader.resolveAssetPath(noteId)?.let { candidates.add(it) }
        candidates.add("${LocalModeConfig.LOCAL_VAULT_ASSET_DIR}/notes/$noteId.bin")
        candidates.add("${LocalModeConfig.LOCAL_VAULT_ASSET_DIR}/notes/${noteId.lowercase(Locale.ROOT)}.bin")

        for (assetPath in candidates) {
            val rawJson = LocalVaultCrypto.readAssetUtf8(context.applicationContext, assetPath) ?: continue
            return parseNoteJson(rawJson, noteId)
        }
        return null
    }

    fun parseNoteJson(rawJson: String, fallbackId: String = ""): JsonNoteDocument? {
        return try {
            val root = JSONObject(rawJson)
            val secArr = root.optJSONArray("sections") ?: JSONArray()
            val sections = ArrayList<JsonNoteSection>(secArr.length())
            for (i in 0 until secArr.length()) {
                val sObj = secArr.optJSONObject(i) ?: continue
                val bullets = parseStringArray(sObj.optJSONArray("bullets"))
                val keyPoints = parseStringArray(sObj.optJSONArray("keyPoints"))
                val rowsArr = sObj.optJSONArray("formulasOrTables")
                val rows = if (rowsArr != null) {
                    (0 until rowsArr.length()).mapNotNull { idx ->
                        val rObj = rowsArr.optJSONObject(idx) ?: return@mapNotNull null
                        val lbl = rObj.optString("label", "").trim()
                        val valStr = rObj.optString("value", "").trim()
                        if (lbl.isEmpty() && valStr.isEmpty()) null else JsonNoteTableRow(lbl, valStr)
                    }
                } else emptyList()
                sections.add(
                    JsonNoteSection(
                        heading = sObj.optString("heading", "Section ${i + 1}"),
                        summary = sObj.optString("summary", ""),
                        bullets = bullets,
                        keyPoints = keyPoints,
                        formulasOrTables = rows,
                        tip = sObj.optString("tip", "")
                    )
                )
            }
            val langs = parseStringArray(root.optJSONArray("languages")).ifEmpty { listOf("en") }
            val oneLiners = parseStringArray(root.optJSONArray("quickRevisionOneLiners"))
            JsonNoteDocument(
                id = root.optString("id", fallbackId),
                title = root.optString("title", "Study Notes"),
                subtitle = root.optString("subtitle", ""),
                subject = root.optString("subject", ""),
                examTag = root.optString("examTag", ""),
                languages = langs,
                estimatedReadMins = root.optInt("estimatedReadMins", 8).coerceAtLeast(1),
                sections = sections,
                quickRevisionOneLiners = oneLiners
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length())
            .map { arr.optString(it, "").trim() }
            .filter { it.isNotEmpty() }
    }
}
