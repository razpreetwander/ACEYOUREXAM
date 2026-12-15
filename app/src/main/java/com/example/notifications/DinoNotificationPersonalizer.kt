package com.example.notifications

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StudentNotifSnapshot(
    val firstName: String,
    val examGoal: String,
    val streakDays: Int,
    val diamonds: Int,
    val nextUnlockNeeded: Int,
    val canUnlockNextDino: Boolean,
    val todayStudyMinutes: Int,
    val dailyTargetMinutes: Int,
    val didTestToday: Boolean,
    val pausedTestId: String?,
    val pausedQuestionNum: Int,
    val totalTestsAttempted: Int,
    val avgAccuracyPct: Int,
    val recentSubject: String,
    val hoursSinceActive: Long,
    val batteryPct: Int,
    val isCharging: Boolean,
    val isTakingTest: Boolean
)

/**
 * Reads lightweight user stats and battery telemetry directly from `ace_your_exam_prefs`
 * so scheduled background notifications work reliably even after process death.
 */
object DinoNotificationPersonalizer {

    private val SUBJECT_FALLBACKS = listOf(
        "Polity", "Static GK", "Punjab GK", "Maths", "Reasoning", "History", "English"
    )
    private val LEFTOVER_PLACEHOLDERS = Regex("\\{[^}]+\\}")

    fun captureSnapshot(context: Context): StudentNotifSnapshot {
        val prefs = context.getSharedPreferences("ace_your_exam_prefs", Context.MODE_PRIVATE)
        val rawName = prefs.getString("user_name", "")?.trim().orEmpty()
        val firstName = rawName
            .substringBefore(" ")
            .trim()
            .takeIf { it.isNotBlank() && !it.equals("Student", ignoreCase = true) }
            ?: "Dost"

        val examGoal = prefs.getString("user_goal", "")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "Exam"

        val uid = prefs.getString("local_user_uid", "")?.trim().orEmpty().ifBlank { "1" }
        val streak = maxOf(
            prefs.getInt("notif_snapshot_streak", 0),
            prefs.getInt("streak_count_$uid", 1),
            1
        )

        val diamonds = maxOf(
            prefs.getInt("notif_snapshot_diamonds", 0),
            prefs.getInt("user_diamonds", 0)
        )
        val unlockedIds = prefs.getStringSet("unlocked_dino_char_ids", emptySet())
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            ?: emptySet()
        val nextLockedPrice = listOf(1 to 100, 2 to 200, 3 to 300, 4 to 400)
            .firstOrNull { (id, _) -> id !in unlockedIds }
            ?.second
            ?: 400
        val canUnlockNext = unlockedIds.size < 4 && diamonds >= nextLockedPrice
        val gapToNext = (nextLockedPrice - diamonds).coerceAtLeast(0)

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val savedDate = prefs.getString("today_study_date", "")
        val todayMinutes = if (savedDate == todayStr) {
            prefs.getInt("today_study_minutes", 0).coerceAtLeast(0)
        } else {
            0
        }
        val dailyTarget = prefs.getInt("daily_study_target_minutes", 60).coerceAtLeast(15)

        val (pausedId, pausedNum) = readPausedTest(prefs)
        val (attemptCount, avgAcc, didToday, latestSubject) = readAttemptSummary(prefs, todayStr)

        val lastActiveMs = prefs.getLong("last_active_epoch_ms", System.currentTimeMillis())
        val hoursAway = ((System.currentTimeMillis() - lastActiveMs).coerceAtLeast(0L)) / (1000L * 60L * 60L)

        val (batPct, charging) = readBatteryState(context)
        val isTakingTest = prefs.getBoolean("notif_is_taking_test", false)

        return StudentNotifSnapshot(
            firstName = firstName,
            examGoal = examGoal,
            streakDays = streak,
            diamonds = diamonds,
            nextUnlockNeeded = if (gapToNext > 0) gapToNext else diamonds,
            canUnlockNextDino = canUnlockNext,
            todayStudyMinutes = todayMinutes,
            dailyTargetMinutes = dailyTarget,
            didTestToday = didToday,
            pausedTestId = pausedId,
            pausedQuestionNum = pausedNum,
            totalTestsAttempted = attemptCount,
            avgAccuracyPct = avgAcc,
            recentSubject = latestSubject,
            hoursSinceActive = hoursAway,
            batteryPct = batPct,
            isCharging = charging,
            isTakingTest = isTakingTest
        )
    }

    fun formatTemplate(template: String, snap: StudentNotifSnapshot): String {
        val remainingMins = (snap.dailyTargetMinutes - snap.todayStudyMinutes).coerceAtLeast(5)
        var text = template
            .replace("{name}", snap.firstName)
            .replace("{exam}", snap.examGoal)
            .replace("{din}", snap.streakDays.toString())
            .replace("{count}", snap.diamonds.coerceAtLeast(10).toString())
            .replace("{num}", snap.pausedQuestionNum.coerceAtLeast(1).toString())
            .replace("{baki}", remainingMins.toString())
            .replace("{score}", "${snap.avgAccuracyPct}%")
            .replace("{subject}", snap.recentSubject)
            .replace("{topic}", snap.recentSubject)
            .replace("{tests}", snap.totalTestsAttempted.coerceAtLeast(1).toString())
            .replace("{accuracy}", snap.avgAccuracyPct.toString())
        text = LEFTOVER_PLACEHOLDERS.replace(text, "")
        return text.replace(Regex(" {2,}"), " ").trim()
    }

    private fun readPausedTest(prefs: android.content.SharedPreferences): Pair<String?, Int> {
        val raw = prefs.getString("paused_test", null) ?: return null to 1
        return try {
            val obj = JSONObject(raw)
            val id = obj.optString("testId", "").trim().takeIf { it.isNotBlank() }
            val qNum = obj.optInt("currentIndex", 0).coerceAtLeast(0) + 1
            id to qNum
        } catch (_: Exception) {
            null to 1
        }
    }

    private data class AttemptSummary(
        val count: Int,
        val avgAccuracy: Int,
        val didTestToday: Boolean,
        val subject: String
    )

    private fun readAttemptSummary(
        prefs: android.content.SharedPreferences,
        todayStr: String
    ): AttemptSummary {
        val jsonStr = prefs.getString("saved_test_attempts_json", null)
        if (jsonStr.isNullOrBlank()) {
            return AttemptSummary(0, 75, false, SUBJECT_FALLBACKS.random())
        }
        return try {
            val arr = JSONArray(jsonStr)
            val len = arr.length()
            if (len == 0) {
                return AttemptSummary(0, 75, false, SUBJECT_FALLBACKS.random())
            }
            var accSum = 0.0
            var accCount = 0
            var didToday = false
            var pickedSubj = SUBJECT_FALLBACKS.random()
            for (i in 0 until len) {
                val obj = arr.optJSONObject(i) ?: continue
                val acc = obj.optDouble("accuracyPercentage", -1.0)
                if (acc >= 0.0) {
                    accSum += acc
                    accCount++
                }
                val ts = obj.optLong("timestampMillis", 0L)
                if (ts > 0L) {
                    val dStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))
                    if (dStr == todayStr) didToday = true
                }
                val subj = obj.optString("subject", "").trim()
                if (i == len - 1 && subj.isNotBlank()) {
                    pickedSubj = subj
                }
            }
            val avg = if (accCount > 0) (accSum / accCount).toInt().coerceIn(25, 100) else 75
            AttemptSummary(len, avg, didToday, pickedSubj)
        } catch (_: Exception) {
            AttemptSummary(0, 75, false, SUBJECT_FALLBACKS.random())
        }
    }

    private fun readBatteryState(context: Context): Pair<Int, Boolean> {
        return try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 50
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            pct to charging
        } catch (_: Exception) {
            50 to false
        }
    }
}
