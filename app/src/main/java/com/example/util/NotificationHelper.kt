package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    const val CHANNEL_REMINDERS = "channel_study_reminders"
    const val CHANNEL_EXAM_ALERTS = "channel_exam_alerts"
    const val CHANNEL_STREAKS = "channel_streak_alerts"
    const val CHANNEL_FOCUS_TIMER = "channel_focus_timer"

    const val NOTIF_ID_FOCUS_TIMER = 999

    fun initChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDERS,
                "Study Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily study time alerts to keep your prep on track"
                enableVibration(false)
                setSound(null, null)
            }

            val examChannel = NotificationChannel(
                CHANNEL_EXAM_ALERTS,
                "Exam & Test Notices",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notice board updates and test series announcements"
                enableVibration(false)
                setSound(null, null)
            }

            val streakChannel = NotificationChannel(
                CHANNEL_STREAKS,
                "Streak & Leaderboard",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Friend streak and weekly leaderboard alerts"
                enableVibration(false)
                setSound(null, null)
            }

            val focusTimerChannel = NotificationChannel(
                CHANNEL_FOCUS_TIMER,
                "Focus Timer Live",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent live countdown for your active study sessions"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }

            notificationManager.createNotificationChannels(
                listOf(reminderChannel, examChannel, streakChannel, focusTimerChannel)
            )
        }
    }

    /**
     * Clean, reliable notification that renders properly across all OEMs without phantom vibrations
     */
    fun sendNotification(
        context: Context,
        title: String,
        message: String,
        channelId: String = CHANNEL_REMINDERS,
        notificationId: Int = 101,
        streakBadgeText: String? = null
    ) {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val fullTitle = if (!streakBadgeText.isNullOrBlank()) "$title ($streakBadgeText)" else title
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(fullTitle)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setSilent(true)
                .setVibrate(longArrayOf(0L))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

            val notificationManager = NotificationManagerCompat.from(context)
            notificationManager.notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission not yet granted
        } catch (_: Exception) {}
    }

    /**
     * Persistent Sticky Live Focus Timer Notification that stays active even when the app is backgrounded
     */
    fun showOngoingFocusNotification(
        context: Context,
        timeRemainingFormatted: String,
        subject: String
    ) {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("navigate_to", "focus")
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIF_ID_FOCUS_TIMER,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_FOCUS_TIMER)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Focus Session: $subject")
                .setContentText("$timeRemainingFormatted remaining")
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pendingIntent)

            NotificationManagerCompat.from(context).notify(NOTIF_ID_FOCUS_TIMER, builder.build())
        } catch (_: Exception) {}
    }

    fun cancelFocusNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIF_ID_FOCUS_TIMER)
        } catch (_: Exception) {}
    }
}
