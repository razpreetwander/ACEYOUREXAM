package com.example.data.supabase

import com.example.data.LeaderboardUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Handles the scalable Leaderboard architecture via Supabase:
 * - Client devices push lightweight daily study/score summaries (throttled, max 1 row per user/day).
 * - Supabase `pg_cron` aggregates Top-100 snapshots once every night at 11:59 PM IST.
 * - Client devices fetch ONE cached single-row snapshot per window (`daily`, `weekly`, `all_time`).
 */
object SupabaseLeaderboardRepository {
    private const val SNAPSHOT_CACHE_TTL_MS = 10 * 60 * 1000L // 10 minutes client-side cache
    private const val MIN_UPSERT_INTERVAL_MS = 3 * 60 * 1000L // prevent spam writes during focus timer

    private val _dailySnapshot = MutableStateFlow<List<LeaderboardUser>>(emptyList())
    val dailySnapshot: StateFlow<List<LeaderboardUser>> = _dailySnapshot.asStateFlow()

    private val _snapshotDateLabel = MutableStateFlow("11:59 PM Daily Snapshot")
    val snapshotDateLabel: StateFlow<String> = _snapshotDateLabel.asStateFlow()

    @Volatile
    private var lastFetchAtByWindow = HashMap<String, Long>()

    @Volatile
    private var lastUpsertMillis: Long = 0L

    private fun todayIstKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }
        return sdf.format(Date())
    }

    /**
     * Upserts the user's cumulative daily study metrics into `leaderboard_daily_inputs`
     * so tonight's 11:59 PM IST batch cron includes this student cleanly.
     */
    suspend fun pushDailyStudyMetrics(
        uid: String,
        displayName: String,
        username: String,
        targetExam: String,
        userDigit: Int,
        avatarBgColor: Long,
        userCharId: Int,
        userPoseIndex: Int,
        studyMinutesToday: Int,
        testsCompletedToday: Int,
        totalScoreToday: Double,
        accuracyPercent: Int,
        streakDays: Int,
        photoUrl: String = "",
        forceImmediate: Boolean = false
    ) {
        if (!SupabaseClient.isConfigured || uid.isBlank()) return
        val now = System.currentTimeMillis()
        if (!forceImmediate && (now - lastUpsertMillis) < MIN_UPSERT_INTERVAL_MS) return
        lastUpsertMillis = now

        val payload = JSONObject().apply {
            put("day_key", todayIstKey())
            put("uid", uid)
            put("display_name", displayName.ifBlank { "Aspirant" }.take(60))
            put("username", username.ifBlank { "@user_$userDigit" }.take(40))
            put("target_exam", targetExam.ifBlank { "Competitive" }.take(40))
            put("user_digit", userDigit)
            put("avatar_bg_color", avatarBgColor)
            put("user_char_id", userCharId)
            put("user_pose_index", userPoseIndex)
            if (photoUrl.isNotBlank()) put("photo_url", photoUrl)
            put("study_minutes", studyMinutesToday.coerceAtLeast(0))
            put("tests_completed", testsCompletedToday.coerceAtLeast(0))
            put("total_score", totalScoreToday.coerceAtLeast(0.0))
            put("accuracy", accuracyPercent.coerceIn(0, 100))
            put("streak_days", streakDays.coerceAtLeast(0))
        }
        SupabaseClient.upsertRest(
            table = "leaderboard_daily_inputs",
            payload = payload,
            onConflict = "day_key,uid"
        )
    }

    /**
     * Fetches the precomputed Top-100 snapshot row (1 single read across all 100K+ users).
     * Always falls back to the local self entry cleanly if Supabase is unconfigured or offline.
     */
    suspend fun fetchTopSnapshot(
        windowKey: String = "daily",
        currentUid: String,
        localSelfBuilder: () -> LeaderboardUser,
        forceRefresh: Boolean = false
    ): List<LeaderboardUser> {
        val cleanWindow = when (windowKey.lowercase(Locale.ROOT)) {
            "weekly", "week" -> "weekly"
            "all", "all_time", "monthly" -> "all_time"
            else -> "daily"
        }

        val now = System.currentTimeMillis()
        val lastFetch = lastFetchAtByWindow[cleanWindow] ?: 0L
        if (!forceRefresh && _dailySnapshot.value.isNotEmpty() && (now - lastFetch) < SNAPSHOT_CACHE_TTL_MS) {
            return mergeWithLocalUser(_dailySnapshot.value, currentUid, localSelfBuilder())
        }

        if (!SupabaseClient.isConfigured) {
            val localOnly = listOf(localSelfBuilder().copy(rank = 1, isUser = true))
            _dailySnapshot.value = localOnly
            return localOnly
        }

        val res = SupabaseClient.getRest(
            "leaderboard_snapshots?window_key=eq.$cleanWindow&select=window_key,snapshot_date,top_users,updated_at&limit=1"
        )
        if (!res.isSuccess) {
            return if (_dailySnapshot.value.isNotEmpty()) {
                mergeWithLocalUser(_dailySnapshot.value, currentUid, localSelfBuilder())
            } else {
                listOf(localSelfBuilder().copy(rank = 1, isUser = true))
            }
        }

        val rows = SupabaseClient.parseJsonArrayOrNull(res.body) ?: return _dailySnapshot.value
        val firstRow = rows.optJSONObject(0) ?: return listOf(localSelfBuilder().copy(rank = 1, isUser = true))
        val dateStr = firstRow.optString("snapshot_date", "")
        if (dateStr.isNotBlank()) {
            _snapshotDateLabel.value = "Nightly Batch Snapshot • $dateStr"
        }
        val topArr = firstRow.optJSONArray("top_users") ?: JSONArray()
        val parsed = ArrayList<LeaderboardUser>(topArr.length())
        for (i in 0 until topArr.length()) {
            val o = topArr.optJSONObject(i) ?: continue
            val rowUid = o.optString("uid", "")
            val mins = o.optInt("study_minutes", 0)
            val hrsText = if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m"
            val scoreVal = o.optDouble("total_score", 0.0)
            val testsCount = o.optInt("tests_completed", 0)
            parsed.add(
                LeaderboardUser(
                    rank = o.optInt("rank", i + 1),
                    name = o.optString("display_name", "Aspirant"),
                    accuracy = o.optInt("accuracy", 0),
                    studyTime = hrsText,
                    isUser = rowUid == currentUid,
                    username = o.optString("username", "@aspirant_${i + 1}"),
                    targetExam = o.optString("target_exam", "Competitive"),
                    averageScore = if (testsCount > 0) scoreVal / testsCount else 0.0,
                    totalTests = testsCount,
                    streakDays = o.optInt("streak_days", 0),
                    points = o.optDouble("points", 0.0),
                    uid = rowUid,
                    userDigit = o.optInt("user_digit", i + 1),
                    avatarBgColor = o.optLong("avatar_bg_color", 0xFF0284C7L),
                    userCharId = o.optInt("user_char_id", 0),
                    userPoseIndex = o.optInt("user_pose_index", 1),
                    photoUrl = o.optString("photo_url", o.optString("photoUrl", ""))
                )
            )
        }
        lastFetchAtByWindow[cleanWindow] = now
        val merged = mergeWithLocalUser(parsed, currentUid, localSelfBuilder())
        _dailySnapshot.value = merged
        return merged
    }

    private fun mergeWithLocalUser(
        snapshot: List<LeaderboardUser>,
        currentUid: String,
        localSelf: LeaderboardUser
    ): List<LeaderboardUser> {
        val hasSelf = snapshot.any { it.uid == currentUid || it.isUser }
        val combined = if (hasSelf) {
            snapshot.map { if (it.uid == currentUid) it.copy(isUser = true) else it }
        } else {
            snapshot + localSelf.copy(isUser = true)
        }
        return combined
            .sortedByDescending { it.points }
            .mapIndexed { idx, u -> u.copy(rank = idx + 1) }
    }
}
