package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar
import kotlin.random.Random

/**
 * Schedules reliable daily time-window notifications via AlarmManager (`setAndAllowWhileIdle`)
 * with subtle human-like minute jitter (`0..18 min`) and automatic post-fire / reboot rescheduling.
 */
object SmartNotificationScheduler {

    const val ACTION_SMART_NOTIF_SLOT = "com.example.ACTION_SMART_NOTIF_SLOT"
    const val EXTRA_SLOT = "extra_notif_slot"

    private const val REQ_MORNING = 4101
    private const val REQ_MIDDAY = 4102
    private const val REQ_EVENING_STREAK = 4103
    private const val REQ_USER_REMINDER = 4104

    fun scheduleAll(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences("ace_your_exam_prefs", Context.MODE_PRIVATE)
        val studyAlertsEnabled = prefs.getBoolean("notif_study_alerts", true)
        val streakAlertsEnabled = prefs.getBoolean("notif_streak_alerts", true)

        if (studyAlertsEnabled) {
            // Morning daily spark (~07:45 + 0..18m random jitter)
            scheduleNextWindow(
                context = appCtx,
                slot = SmartNotificationEngine.SLOT_MORNING,
                requestCode = REQ_MORNING,
                baseHour = 7,
                baseMinute = 45,
                jitterMinutes = 18
            )
            // Midday practice / paused test check (~13:15 + 0..20m jitter)
            scheduleNextWindow(
                context = appCtx,
                slot = SmartNotificationEngine.SLOT_MIDDAY,
                requestCode = REQ_MIDDAY,
                baseHour = 13,
                baseMinute = 15,
                jitterMinutes = 20
            )
        } else {
            cancelSlot(appCtx, SmartNotificationEngine.SLOT_MORNING, REQ_MORNING)
            cancelSlot(appCtx, SmartNotificationEngine.SLOT_MIDDAY, REQ_MIDDAY)
        }

        if (studyAlertsEnabled || streakAlertsEnabled) {
            // Evening streak saver & bedtime revision (~20:30 + 0..20m jitter)
            scheduleNextWindow(
                context = appCtx,
                slot = SmartNotificationEngine.SLOT_EVENING_STREAK,
                requestCode = REQ_EVENING_STREAK,
                baseHour = 20,
                baseMinute = 30,
                jitterMinutes = 20
            )
        } else {
            cancelSlot(appCtx, SmartNotificationEngine.SLOT_EVENING_STREAK, REQ_EVENING_STREAK)
        }

        // User-selected custom reminder time from LessonReminderDialog
        val userReminderActive = prefs.getBoolean("reminder_active", false)
        if (userReminderActive) {
            val h = prefs.getInt("reminder_hour", 18).coerceIn(0, 23)
            val m = prefs.getInt("reminder_minute", 0).coerceIn(0, 59)
            scheduleNextWindow(
                context = appCtx,
                slot = SmartNotificationEngine.SLOT_USER_REMINDER,
                requestCode = REQ_USER_REMINDER,
                baseHour = h,
                baseMinute = m,
                jitterMinutes = 0
            )
        } else {
            cancelSlot(appCtx, SmartNotificationEngine.SLOT_USER_REMINDER, REQ_USER_REMINDER)
        }
    }

    fun rescheduleSlotForTomorrow(context: Context, slot: String) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences("ace_your_exam_prefs", Context.MODE_PRIVATE)
        when (slot) {
            SmartNotificationEngine.SLOT_MORNING ->
                scheduleNextWindow(appCtx, slot, REQ_MORNING, 7, 45, 18, forceNextDay = true)
            SmartNotificationEngine.SLOT_MIDDAY ->
                scheduleNextWindow(appCtx, slot, REQ_MIDDAY, 13, 15, 20, forceNextDay = true)
            SmartNotificationEngine.SLOT_EVENING_STREAK ->
                scheduleNextWindow(appCtx, slot, REQ_EVENING_STREAK, 20, 30, 20, forceNextDay = true)
            SmartNotificationEngine.SLOT_USER_REMINDER -> {
                if (prefs.getBoolean("reminder_active", false)) {
                    val h = prefs.getInt("reminder_hour", 18).coerceIn(0, 23)
                    val m = prefs.getInt("reminder_minute", 0).coerceIn(0, 59)
                    scheduleNextWindow(appCtx, slot, REQ_USER_REMINDER, h, m, 0, forceNextDay = true)
                }
            }
        }
    }

    private fun scheduleNextWindow(
        context: Context,
        slot: String,
        requestCode: Int,
        baseHour: Int,
        baseMinute: Int,
        jitterMinutes: Int,
        forceNextDay: Boolean = false
    ) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, baseHour)
                set(Calendar.MINUTE, baseMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (jitterMinutes > 0) {
                    add(Calendar.MINUTE, Random.nextInt(0, jitterMinutes + 1))
                }
                if (forceNextDay || timeInMillis <= System.currentTimeMillis() + 60_000L) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }

            val intent = Intent(context, SmartNotificationReceiver::class.java).apply {
                action = ACTION_SMART_NOTIF_SLOT
                putExtra(EXTRA_SLOT, slot)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            }
        } catch (_: Throwable) {}
    }

    private fun cancelSlot(context: Context, slot: String, requestCode: Int) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, SmartNotificationReceiver::class.java).apply {
                action = ACTION_SMART_NOTIF_SLOT
                putExtra(EXTRA_SLOT, slot)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        } catch (_: Throwable) {}
    }
}
