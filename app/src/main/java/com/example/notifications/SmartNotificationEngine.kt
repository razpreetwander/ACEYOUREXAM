package com.example.notifications

import android.content.Context
import android.content.SharedPreferences
import com.example.util.NotificationHelper
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Selects context-aware, non-repeating random Dino notifications at appropriate times of day
 * while strictly enforcing quiet hours, cooldowns, and daily anti-spam caps.
 */
object SmartNotificationEngine {

    const val SLOT_MORNING = "slot_morning"
    const val SLOT_MIDDAY = "slot_midday"
    const val SLOT_EVENING_STREAK = "slot_evening_streak"
    const val SLOT_USER_REMINDER = "slot_user_reminder"

    private const val PREFS_NAME = "ace_your_exam_prefs"
    private const val MAX_DAILY_SCHEDULED_NOTIFS = 3
    private const val MIN_COOLDOWN_MS = 9_000_000L // 2.5 hours between regular nudges
    private const val MIN_BATTERY_COOLDOWN_MS = 20 * 60 * 1000L // 20 mins between battery warnings
    private const val RECENT_HISTORY_LIMIT = 18

    fun handleScheduledSlot(context: Context, slot: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("notif_study_alerts", true) && slot != SLOT_EVENING_STREAK) return
        if (slot == SLOT_EVENING_STREAK && !prefs.getBoolean("notif_streak_alerts", true) &&
            !prefs.getBoolean("notif_study_alerts", true)
        ) {
            return
        }

        val now = Calendar.getInstance()
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val minute = now.get(Calendar.MINUTE)
        // Strict quiet hours (23:15 - 06:44)
        if ((hour == 23 && minute >= 15) || hour < 6 || (hour == 6 && minute < 45)) {
            return
        }

        val snap = DinoNotificationPersonalizer.captureSnapshot(context)
        if (snap.isTakingTest) return
        if (!canSendScheduledNow(prefs, allowBypassCooldown = (slot == SLOT_USER_REMINDER))) return

        val isSunday = now.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
        val streakAlertsEnabled = prefs.getBoolean("notif_streak_alerts", true)
        val newTestsEnabled = prefs.getBoolean("notif_new_tests", true)

        val candidateCategories: List<NotifCategory> = when (slot) {
            SLOT_MORNING -> when {
                snap.hoursSinceActive >= 72 -> listOf(NotifCategory.AWAY_3D_PLUS)
                snap.hoursSinceActive >= 48 -> listOf(NotifCategory.AWAY_2D)
                isSunday && snap.totalTestsAttempted > 0 && newTestsEnabled ->
                    listOf(NotifCategory.WEEKLY_SUMMARY, NotifCategory.MORNING)
                else -> listOf(NotifCategory.MORNING)
            }

            SLOT_MIDDAY -> when {
                snap.todayStudyMinutes >= snap.dailyTargetMinutes && snap.didTestToday -> return
                snap.pausedTestId != null && snap.hoursSinceActive >= 3 -> listOf(NotifCategory.PAUSED_TEST)
                snap.hoursSinceActive in 24..47 -> listOf(NotifCategory.AWAY_1D)
                snap.canUnlockNextDino -> listOf(NotifCategory.DIAMONDS_UNLOCK, NotifCategory.MIDDAY)
                snap.isCharging && snap.hoursSinceActive >= 2 -> listOf(NotifCategory.CHARGER_IDLE, NotifCategory.MIDDAY)
                else -> listOf(NotifCategory.MIDDAY)
            }

            SLOT_USER_REMINDER -> when {
                snap.pausedTestId != null -> listOf(NotifCategory.PAUSED_TEST)
                hour in 6..11 -> listOf(NotifCategory.MORNING)
                hour in 12..16 -> listOf(NotifCategory.MIDDAY)
                hour >= 20 && streakAlertsEnabled && snap.streakDays >= 2 && !snap.didTestToday ->
                    listOf(NotifCategory.STREAK_DANGER, NotifCategory.NIGHT_REVISION)
                hour >= 20 -> listOf(NotifCategory.NIGHT_REVISION)
                else -> listOf(NotifCategory.EVENING_GOAL)
            }

            SLOT_EVENING_STREAK -> when {
                snap.didTestToday && snap.todayStudyMinutes >= snap.dailyTargetMinutes -> return
                snap.pausedTestId != null -> listOf(NotifCategory.PAUSED_TEST)
                streakAlertsEnabled && snap.streakDays >= 1 && !snap.didTestToday ->
                    listOf(NotifCategory.STREAK_DANGER)
                snap.hoursSinceActive in 5..23 -> listOf(NotifCategory.AWAY_5H, NotifCategory.EVENING_GOAL)
                else -> listOf(NotifCategory.EVENING_GOAL, NotifCategory.NIGHT_REVISION)
            }

            else -> listOf(NotifCategory.MIDDAY)
        }

        val pool = DinoNotificationCatalog.allTemplates.filter { it.category in candidateCategories }
        val chosen = pickFreshTemplate(pool, prefs) ?: return
        dispatchTemplateNotification(
            context = context,
            prefs = prefs,
            template = chosen,
            snap = snap,
            channelId = if (chosen.category == NotifCategory.STREAK_DANGER) {
                NotificationHelper.CHANNEL_STREAKS
            } else {
                NotificationHelper.CHANNEL_REMINDERS
            },
            notificationId = when (slot) {
                SLOT_MORNING -> 2101
                SLOT_MIDDAY -> 2102
                SLOT_EVENING_STREAK -> 2103
                SLOT_USER_REMINDER -> 2104
                else -> 2105
            },
            countAgainstDailyCap = true
        )
    }

    fun handleBatteryStateChanged(context: Context, batteryPct: Int, isCharging: Boolean) {
        if (batteryPct !in 0..100) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("notif_study_alerts", true)) return

        // Hysteresis reset so alerts only fire once per discharge/charge cycle
        if (batteryPct >= 25 && prefs.getInt("notif_bat_low_tier_sent", 100) != 100) {
            prefs.edit().putInt("notif_bat_low_tier_sent", 100).apply()
        }
        if (batteryPct <= 90 && prefs.getBoolean("notif_bat_full_sent", false)) {
            prefs.edit().putBoolean("notif_bat_full_sent", false).apply()
        }

        val snap = DinoNotificationPersonalizer.captureSnapshot(context)
        if (snap.isTakingTest) return

        val lastBatAlertMs = prefs.getLong("notif_last_bat_sent_ms", 0L)
        if (System.currentTimeMillis() - lastBatAlertMs < MIN_BATTERY_COOLDOWN_MS) return

        val lastTier = prefs.getInt("notif_bat_low_tier_sent", 100)
        val targetCategory: NotifCategory? = when {
            !isCharging && batteryPct <= 1 && lastTier > 1 -> NotifCategory.BATTERY_1
            !isCharging && batteryPct in 2..5 && lastTier > 5 -> NotifCategory.BATTERY_5
            !isCharging && batteryPct in 6..15 && lastTier > 15 -> NotifCategory.BATTERY_15
            isCharging && batteryPct >= 99 && !prefs.getBoolean("notif_bat_full_sent", false) -> NotifCategory.BATTERY_FULL
            else -> null
        }

        if (targetCategory == null) return
        val pool = DinoNotificationCatalog.allTemplates.filter { it.category == targetCategory }
        val chosen = pickFreshTemplate(pool, prefs) ?: return

        dispatchTemplateNotification(
            context = context,
            prefs = prefs,
            template = chosen,
            snap = snap,
            channelId = NotificationHelper.CHANNEL_REMINDERS,
            notificationId = 2201,
            countAgainstDailyCap = false
        )

        prefs.edit().apply {
            putLong("notif_last_bat_sent_ms", System.currentTimeMillis())
            when (targetCategory) {
                NotifCategory.BATTERY_1 -> putInt("notif_bat_low_tier_sent", 1)
                NotifCategory.BATTERY_5 -> putInt("notif_bat_low_tier_sent", 5)
                NotifCategory.BATTERY_15 -> putInt("notif_bat_low_tier_sent", 15)
                NotifCategory.BATTERY_FULL -> putBoolean("notif_bat_full_sent", true)
                else -> Unit
            }
            apply()
        }
    }

    private fun canSendScheduledNow(prefs: SharedPreferences, allowBypassCooldown: Boolean): Boolean {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val savedDate = prefs.getString("notif_sent_date", "")
        val countToday = if (savedDate == todayStr) prefs.getInt("notif_sent_count_today", 0) else 0
        if (countToday >= MAX_DAILY_SCHEDULED_NOTIFS) return false

        val lastSentMs = prefs.getLong("notif_last_sent_epoch_ms", 0L)
        if (!allowBypassCooldown && System.currentTimeMillis() - lastSentMs < MIN_COOLDOWN_MS) {
            return false
        }
        return true
    }

    private fun pickFreshTemplate(
        candidates: List<DinoNotifTemplate>,
        prefs: SharedPreferences
    ): DinoNotifTemplate? {
        if (candidates.isEmpty()) return null
        val recentIds = readRecentIds(prefs)
        val fresh = candidates.filter { it.id !in recentIds }
        val picked = (fresh.ifEmpty { candidates }).random()
        val updatedRecent = (recentIds.filter { it != picked.id } + picked.id).takeLast(RECENT_HISTORY_LIMIT)
        writeRecentIds(prefs, updatedRecent)
        return picked
    }

    private fun readRecentIds(prefs: SharedPreferences): List<String> {
        val raw = prefs.getString("notif_recent_ids", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeRecentIds(prefs: SharedPreferences, ids: List<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        prefs.edit().putString("notif_recent_ids", arr.toString()).apply()
    }

    private fun dispatchTemplateNotification(
        context: Context,
        prefs: SharedPreferences,
        template: DinoNotifTemplate,
        snap: StudentNotifSnapshot,
        channelId: String,
        notificationId: Int,
        countAgainstDailyCap: Boolean
    ) {
        val finalTitle = DinoNotificationPersonalizer.formatTemplate(template.title, snap)
        val finalMessage = DinoNotificationPersonalizer.formatTemplate(template.bodyTemplate, snap)
        val finalFooter = DinoNotificationPersonalizer.formatTemplate(template.footerHint, snap)
        val badgeText = when (template.category) {
            NotifCategory.STREAK_DANGER -> "🔥 ${snap.streakDays}d Streak"
            NotifCategory.BATTERY_15, NotifCategory.BATTERY_5, NotifCategory.BATTERY_1 -> "🔋 ${snap.batteryPct}% Battery"
            NotifCategory.BATTERY_FULL -> "⚡ 100% Charged"
            NotifCategory.DIAMONDS_UNLOCK -> "💎 ${snap.diamonds} Diamonds"
            NotifCategory.PAUSED_TEST -> "▶ Q.${snap.pausedQuestionNum} Saved"
            else -> template.voice.displayName
        }

        NotificationHelper.initChannels(context)
        NotificationHelper.sendCustomDinoNotification(
            context = context,
            voice = template.voice,
            badgeText = badgeText,
            title = finalTitle,
            message = finalMessage,
            footerHint = finalFooter,
            ctaLabel = template.ctaLabel,
            channelId = channelId,
            notificationId = notificationId,
            destinationRoute = template.destinationRoute
        )

        if (countAgainstDailyCap) {
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val prevCount = if (prefs.getString("notif_sent_date", "") == todayStr) {
                prefs.getInt("notif_sent_count_today", 0)
            } else {
                0
            }
            prefs.edit()
                .putString("notif_sent_date", todayStr)
                .putInt("notif_sent_count_today", prevCount + 1)
                .putLong("notif_last_sent_epoch_ms", System.currentTimeMillis())
                .apply()
        }
    }
}
