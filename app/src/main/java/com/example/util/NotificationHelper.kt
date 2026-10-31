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
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Daily study time alerts to keep your prep on track"
                enableVibration(true)
            }

            val examChannel = NotificationChannel(
                CHANNEL_EXAM_ALERTS,
                "Exam & Test Notices",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notice board updates and test series announcements"
            }

            val streakChannel = NotificationChannel(
                CHANNEL_STREAKS,
                "Streak & Leaderboard",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Friend streak and weekly leaderboard alerts"
                enableVibration(true)
            }

            val focusTimerChannel = NotificationChannel(
                CHANNEL_FOCUS_TIMER,
                "Focus Timer Live",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent live countdown for your active study sessions"
                setShowBadge(false)
            }

            notificationManager.createNotificationChannels(
                listOf(reminderChannel, examChannel, streakChannel, focusTimerChannel)
            )
        }
    }

    /**
     * Custom Rich Notification featuring AceYourExam branding, Dino mascot, and custom card UI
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

            // Custom Collapsed RemoteViews
            val smallViews = RemoteViews(context.packageName, R.layout.custom_notification_small).apply {
                setTextViewText(R.id.notif_title, title)
                setTextViewText(R.id.notif_message, message)
                if (!streakBadgeText.isNullOrBlank()) {
                    setTextViewText(R.id.notif_badge_streak, streakBadgeText)
                }
            }

            // Custom Expanded RemoteViews
            val largeViews = RemoteViews(context.packageName, R.layout.custom_notification_large).apply {
                setTextViewText(R.id.notif_title_large, title)
                setTextViewText(R.id.notif_message_large, message)
                if (!streakBadgeText.isNullOrBlank()) {
                    setTextViewText(R.id.notif_large_badge, streakBadgeText)
                }
            }

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_opening_splash_dino)
                .setContentTitle(title)
                .setContentText(message)
                .setCustomContentView(smallViews)
                .setCustomBigContentView(largeViews)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

            val notificationManager = NotificationManagerCompat.from(context)
            notificationManager.notify(notificationId, builder.build())
        } catch (e: SecurityException) {
            // Permission not yet granted
        } catch (e: Exception) {
            // Safe fallback to standard notification if OEM device restricts RemoteViews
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
                val fallbackBuilder = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(R.drawable.ic_opening_splash_dino)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)
                NotificationManagerCompat.from(context).notify(notificationId, fallbackBuilder.build())
            } catch (_: Exception) {}
        }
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

            val timerViews = RemoteViews(context.packageName, R.layout.custom_notification_timer).apply {
                setTextViewText(R.id.timer_notif_countdown, timeRemainingFormatted)
                setTextViewText(R.id.timer_notif_subject, "Subject: $subject")
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_FOCUS_TIMER)
                .setSmallIcon(R.drawable.ic_opening_splash_dino)
                .setContentTitle("Focus Session: $subject")
                .setContentText("$timeRemainingFormatted remaining")
                .setCustomContentView(timerViews)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setPriority(NotificationCompat.PRIORITY_LOW)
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
