package com.example.data.supabase

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Modular repository backing up and restoring user Diamonds and unlocked test/batch purchases
 * in Supabase `public.user_purchase_backups` (single-row per user, zero Firestore scans).
 */
object SupabasePurchaseBackupRepository {

    data class PurchaseBackupSnapshot(
        val uid: String,
        val diamonds: Long,
        val unlockAll: Boolean,
        val unlockedFolderIds: Set<String>,
        val purchasedTestIds: Set<String>,
        val updatedAtMs: Long
    )

    suspend fun upsertBackup(
        uid: String,
        diamonds: Long,
        unlockAll: Boolean,
        unlockedFolderIds: Set<String>,
        purchasedTestIds: Set<String>
    ): Boolean {
        val cleanUid = uid.trim()
        if (!SupabaseClient.isConfigured || cleanUid.isBlank()) return false

        val payload = JSONObject().apply {
            put("uid", cleanUid.take(128))
            put("diamonds", diamonds.coerceAtLeast(0L))
            put("unlock_all", unlockAll)
            put("unlocked_folder_ids", JSONArray(unlockedFolderIds.filter { it.isNotBlank() }.distinct()))
            put("purchased_test_ids", JSONArray(purchasedTestIds.filter { it.isNotBlank() }.distinct()))
            put("updated_at", formatIsoUtc(System.currentTimeMillis()))
        }

        return SupabaseClient.upsertRest(
            table = "user_purchase_backups",
            payload = payload,
            onConflict = "uid"
        ).isSuccess
    }

    suspend fun fetchBackup(uid: String): PurchaseBackupSnapshot? {
        val cleanUid = uid.trim()
        if (!SupabaseClient.isConfigured || cleanUid.isBlank()) return null

        val res = SupabaseClient.getRest(
            "user_purchase_backups?uid=eq.${Uri.encode(cleanUid)}&select=uid,diamonds,unlock_all,unlocked_folder_ids,purchased_test_ids,updated_at&limit=1"
        )
        if (!res.isSuccess) return null

        val rows = SupabaseClient.parseJsonArrayOrNull(res.body) ?: return null
        val row = rows.optJSONObject(0) ?: return null

        return PurchaseBackupSnapshot(
            uid = row.optString("uid", cleanUid),
            diamonds = row.optLong("diamonds", 0L).coerceAtLeast(0L),
            unlockAll = row.optBoolean("unlock_all", false),
            unlockedFolderIds = parseStringSet(row.optJSONArray("unlocked_folder_ids")),
            purchasedTestIds = parseStringSet(row.optJSONArray("purchased_test_ids")),
            updatedAtMs = parseIsoUtcMillis(row.optString("updated_at", ""))
        )
    }

    private fun parseStringSet(arr: JSONArray?): Set<String> {
        if (arr == null || arr.length() == 0) return emptySet()
        val out = LinkedHashSet<String>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "").trim()
            if (s.isNotBlank()) out.add(s)
        }
        return out
    }

    private fun formatIsoUtc(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(ms))
    }

    private fun parseIsoUtcMillis(iso: String): Long {
        if (iso.isBlank()) return 0L
        return try {
            val core = iso.trim()
                .substringBefore(".")
                .substringBefore("+")
                .removeSuffix("Z")
                .take(19)
            if (core.length < 19) return 0L
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            sdf.parse(core)?.time ?: 0L
        } catch (_: Throwable) {
            0L
        }
    }
}
